package be.alterra.morphehelper.desktop;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/** Desktop application window for helper status, source order, cache, and downloads. */
final class SettingsWindow {

    private static final Color BG = new Color(0x0A1020);
    private static final Color HEADER_TOP = new Color(0x0C1932);
    private static final Color HEADER_BOTTOM = new Color(0x163666);
    private static final Color CARD = new Color(0x111C30);
    private static final Color CARD_BORDER = new Color(0x223654);
    private static final Color ROW = new Color(0x16243B);
    private static final Color TEXT = new Color(0xEEF4FF);
    private static final Color MUTED = new Color(0x96A9C8);
    private static final Color ACCENT = new Color(0x4C8DFF);
    private static final Color ACCENT_SOFT = new Color(0x1E3A66);
    private static final Color GREEN = new Color(0x3DDC97);
    private static final Color WARN = new Color(0xF5B85B);
    private static final Color TRACK_OFF = new Color(0x2A3B58);
    private static final int WINDOW_WIDTH = 1000;
    private static final int WINDOW_HEIGHT = 760;

    private final HelperSettings settings;
    private final boolean redactDataPath;
    private final JPanel root;
    private final JPanel sourceList;
    private final JLabel cacheStats;
    private final JLabel statusLabel;
    private final JLabel connectionsValue;
    private Pill registerPill;
    private Image appIcon;
    private boolean registered;

    private SettingsWindow(HelperSettings settings, boolean redactDataPath) {
        this.settings = settings;
        this.redactDataPath = redactDataPath;
        this.registered = Registration.registrationFile().isFile();
        this.appIcon = loadImage();
        this.cacheStats = new JLabel();
        this.statusLabel = new JLabel("Changes are stored locally in settings.json");
        this.connectionsValue = new JLabel();
        this.root = new JPanel(new BorderLayout());
        root.setBackground(BG);
        root.setPreferredSize(new Dimension(WINDOW_WIDTH, WINDOW_HEIGHT));
        root.add(buildHeader(), BorderLayout.NORTH);

        JPanel content = new JPanel(new GridBagLayout());
        content.setOpaque(false);
        content.setBorder(BorderFactory.createEmptyBorder(18, 22, 16, 22));

        sourceList = new JPanel();
        sourceList.setOpaque(false);
        sourceList.setLayout(new BoxLayout(sourceList, BoxLayout.Y_AXIS));
        JPanel sourcesCard = buildSourcesCard();
        sourcesCard.setPreferredSize(new Dimension(566, 520));
        GridBagConstraints leftConstraints = new GridBagConstraints();
        leftConstraints.gridx = 0;
        leftConstraints.gridy = 0;
        leftConstraints.weightx = 0.6;
        leftConstraints.weighty = 1.0;
        leftConstraints.fill = GridBagConstraints.BOTH;
        leftConstraints.insets = new Insets(0, 0, 0, 9);
        content.add(sourcesCard, leftConstraints);

        JPanel right = new JPanel();
        right.setOpaque(false);
        right.setLayout(new BoxLayout(right, BoxLayout.Y_AXIS));
        JPanel downloadsCard = buildDownloadsCard();
        JPanel cacheCard = buildCacheCard();
        JPanel actionsCard = buildActionsCard();
        lockCardHeight(downloadsCard);
        lockCardHeight(cacheCard);
        lockCardHeight(actionsCard);
        right.add(downloadsCard);
        right.add(Box.createVerticalStrut(14));
        right.add(cacheCard);
        right.add(Box.createVerticalStrut(14));
        right.add(actionsCard);
        right.add(Box.createVerticalGlue());
        GridBagConstraints rightConstraints = new GridBagConstraints();
        rightConstraints.gridx = 1;
        rightConstraints.gridy = 0;
        rightConstraints.weightx = 0.4;
        rightConstraints.weighty = 1.0;
        rightConstraints.fill = GridBagConstraints.BOTH;
        rightConstraints.insets = new Insets(0, 9, 0, 0);
        content.add(right, rightConstraints);
        root.add(content, BorderLayout.CENTER);
        root.add(buildFooter(), BorderLayout.SOUTH);

        rebuildSources();
        refreshDynamicLabels();
    }

    private static void lockCardHeight(JPanel card) {
        Dimension preferred = card.getPreferredSize();
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, preferred.height));
    }

    static void open(HelperSettings settings) {
        if (GraphicsEnvironment.isHeadless()) {
            try {
                Registration.registerRunningJar();
            } catch (Exception error) {
                HelperFiles.log("Could not register helper", error);
            }
            return;
        }
        SwingUtilities.invokeLater(() -> {
            SettingsWindow window = new SettingsWindow(settings, false);
            JFrame frame = new JFrame("Morphe Download Helper Desktop");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setContentPane(window.root);
            frame.setResizable(true);
            frame.pack();
            frame.setMinimumSize(new Dimension(1000, 720));
            frame.setLocationRelativeTo(null);
            if (window.appIcon != null) {
                frame.setIconImage(window.appIcon);
            }
            frame.setVisible(true);
        });
    }

    static void renderScreenshot(File target, HelperSettings settings) throws IOException {
        renderScreenshot(target, settings, WINDOW_WIDTH, WINDOW_HEIGHT);
    }

    static void renderScreenshot(File target, HelperSettings settings,
                                 int width, int height) throws IOException {
        SettingsWindow window = new SettingsWindow(settings, true);
        window.root.setSize(width, height);
        layoutRecursively(window.root);
        layoutRecursively(window.root);
        BufferedImage image = new BufferedImage(width, height,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_RENDERING,
                RenderingHints.VALUE_RENDER_QUALITY);
        window.root.paint(graphics);
        graphics.dispose();
        File parent = target.getAbsoluteFile().getParentFile();
        if (parent != null && !parent.isDirectory()) {
            //noinspection ResultOfMethodCallIgnored
            parent.mkdirs();
        }
        ImageIO.write(image, "png", target);
        HelperFiles.log("Wrote screenshot " + target.getAbsolutePath());
    }

    private JComponent buildHeader() {
        JPanel header = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setPaint(new GradientPaint(0, 0, HEADER_TOP,
                        getWidth(), getHeight(), HEADER_BOTTOM));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.setColor(new Color(0x234A80));
                g2.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
                g2.dispose();
            }
        };
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(20, 24, 20, 24));

        JPanel left = new JPanel();
        left.setOpaque(false);
        left.setLayout(new BoxLayout(left, BoxLayout.X_AXIS));
        JComponent iconView = new JComponent() {
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(58, 58);
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                Shape clip = new Ellipse2D.Double(0, 0, 58, 58);
                g2.setClip(clip);
                if (appIcon != null) {
                    g2.drawImage(appIcon, 0, 0, 58, 58, null);
                } else {
                    g2.setColor(ACCENT);
                    g2.fill(clip);
                    g2.setColor(Color.WHITE);
                    g2.setFont(font(Font.BOLD, 26));
                    g2.drawString("M", 18, 39);
                }
                g2.setClip(null);
                g2.setColor(new Color(0x4B86D9));
                g2.setStroke(new BasicStroke(2f));
                g2.draw(clip);
                g2.dispose();
            }
        };
        left.add(iconView);
        left.add(Box.createHorizontalStrut(14));
        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("Morphe Download Helper");
        title.setForeground(TEXT);
        title.setFont(font(Font.BOLD, 24));
        JLabel subtitle = new JLabel("Desktop companion for Morphe Desktop  ·  downloader, not a patcher");
        subtitle.setForeground(new Color(0xB9CBE8));
        subtitle.setFont(font(Font.PLAIN, 13));
        titles.add(title);
        titles.add(Box.createVerticalStrut(5));
        titles.add(subtitle);
        left.add(titles);
        header.add(left, BorderLayout.WEST);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        registerPill = new Pill(registered ? "Registered with Morphe" : "Not registered yet",
                registered ? new Color(0x163E34) : new Color(0x453616),
                registered ? GREEN : WARN, registered);
        right.add(registerPill);
        right.add(new Pill("v" + BuildInfo.version(), ACCENT_SOFT, new Color(0xD7E6FF), false));
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JPanel buildSourcesCard() {
        RoundedPanel card = new RoundedPanel(CARD, 18, true);
        card.setLayout(new BorderLayout());
        card.setBorder(BorderFactory.createEmptyBorder(18, 20, 16, 20));
        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        JLabel title = new JLabel("Download sources");
        title.setForeground(TEXT);
        title.setFont(font(Font.BOLD, 17));
        JLabel hint = new JLabel("Checked sources are tried from top to bottom. Use the arrows to reorder.");
        hint.setForeground(MUTED);
        hint.setFont(font(Font.PLAIN, 12));
        heading.add(title);
        heading.add(Box.createVerticalStrut(4));
        heading.add(hint);
        heading.add(Box.createVerticalStrut(14));
        card.add(heading, BorderLayout.NORTH);
        card.add(sourceList, BorderLayout.CENTER);
        JLabel note = new JLabel("Browser verification opens only when headless sources are blocked.");
        note.setForeground(new Color(0x7E93B4));
        note.setFont(font(Font.PLAIN, 11));
        note.setBorder(BorderFactory.createEmptyBorder(10, 2, 0, 0));
        card.add(note, BorderLayout.SOUTH);
        return card;
    }

    private void rebuildSources() {
        sourceList.removeAll();
        for (int i = 0; i < settings.sourceOrder.size(); i++) {
            String key = settings.sourceOrder.get(i);
            final int index = i;
            RoundedPanel row = new RoundedPanel(ROW, 12, false);
            row.setLayout(new BorderLayout(10, 0));
            row.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 8));
            row.setPreferredSize(new Dimension(520, 50));
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 50));

            CheckSquare check = new CheckSquare(settings.isSourceEnabled(key));
            check.addActionListener(e -> {
                settings.setSourceEnabled(key, check.isSelected());
                saveSilently();
            });
            row.add(check, BorderLayout.WEST);

            JPanel text = new JPanel();
            text.setOpaque(false);
            text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
            JLabel name = new JLabel(HelperSettings.displayName(key));
            name.setForeground(TEXT);
            name.setFont(font(Font.BOLD, 13));
            JLabel desc = new JLabel(HelperSettings.description(key));
            desc.setForeground(MUTED);
            desc.setFont(font(Font.PLAIN, 11));
            text.add(name);
            text.add(Box.createVerticalStrut(2));
            text.add(desc);
            row.add(text, BorderLayout.CENTER);

            JPanel arrows = new JPanel();
            arrows.setOpaque(false);
            arrows.setLayout(new BoxLayout(arrows, BoxLayout.X_AXIS));
            ArrowButton up = new ArrowButton(true);
            up.setEnabled(index > 0);
            up.addActionListener(e -> {
                settings.moveSource(key, -1);
                rebuildSources();
                saveSilently();
            });
            ArrowButton down = new ArrowButton(false);
            down.setEnabled(index < settings.sourceOrder.size() - 1);
            down.addActionListener(e -> {
                settings.moveSource(key, 1);
                rebuildSources();
                saveSilently();
            });
            arrows.add(up);
            arrows.add(Box.createHorizontalStrut(4));
            arrows.add(down);
            row.add(arrows, BorderLayout.EAST);

            sourceList.add(row);
            sourceList.add(Box.createVerticalStrut(6));
        }
        sourceList.revalidate();
        sourceList.repaint();
    }

    private JPanel buildDownloadsCard() {
        RoundedPanel card = card("Downloads", "Network preferences for large APK transfers");
        JPanel body = cardBody(card);

        addToggleRow(body, "Multi-connection downloads",
                "Split large files over parallel HTTP range requests",
                settings.multiConnectionDownloads,
                enabled -> {
                    settings.multiConnectionDownloads = enabled;
                    saveSilently();
                });
        body.add(Box.createVerticalStrut(10));

        JPanel stepperRow = new JPanel(new BorderLayout(10, 0));
        stepperRow.setOpaque(false);
        JPanel stepperText = new JPanel();
        stepperText.setOpaque(false);
        stepperText.setLayout(new BoxLayout(stepperText, BoxLayout.Y_AXIS));
        JLabel label = new JLabel("Parallel connections");
        label.setForeground(TEXT);
        label.setFont(font(Font.BOLD, 12));
        JLabel desc = new JLabel("Used for files 5 MB and larger");
        desc.setForeground(MUTED);
        desc.setFont(font(Font.PLAIN, 11));
        stepperText.add(label);
        stepperText.add(Box.createVerticalStrut(2));
        stepperText.add(desc);
        stepperRow.add(stepperText, BorderLayout.CENTER);
        JPanel stepper = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
        stepper.setOpaque(false);
        MiniButton minus = new MiniButton("\u2212");
        MiniButton plus = new MiniButton("+");
        connectionsValue.setForeground(TEXT);
        connectionsValue.setFont(font(Font.BOLD, 13));
        connectionsValue.setPreferredSize(new Dimension(20, 24));
        connectionsValue.setHorizontalAlignment(JLabel.CENTER);
        minus.addActionListener(e -> changeConnections(-1));
        plus.addActionListener(e -> changeConnections(1));
        stepper.add(minus);
        stepper.add(connectionsValue);
        stepper.add(plus);
        stepperRow.add(stepper, BorderLayout.EAST);
        fixRowHeight(stepperRow, 38);
        body.add(stepperRow);
        body.add(Box.createVerticalStrut(10));

        addToggleRow(body, "Browser verification",
                "Open Chrome/Edge if a site blocks plain HTTP",
                settings.browserVerification,
                enabled -> {
                    settings.browserVerification = enabled;
                    saveSilently();
                });
        return card;
    }

    private JPanel buildCacheCard() {
        RoundedPanel card = card("Local cache", "Validated APKs are reused for exact repeat requests");
        JPanel body = cardBody(card);
        addToggleRow(body, "Cache validated APKs",
                "Checked before reuse for the exact build",
                settings.cacheEnabled,
                enabled -> {
                    settings.cacheEnabled = enabled;
                    saveSilently();
                });
        body.add(Box.createVerticalStrut(10));
        JPanel stats = new JPanel(new BorderLayout());
        stats.setOpaque(false);
        cacheStats.setForeground(MUTED);
        cacheStats.setFont(font(Font.PLAIN, 12));
        stats.add(cacheStats, BorderLayout.WEST);
        RoundButton clear = new RoundButton("Clear cache", ROW, TEXT, 10);
        clear.setPreferredSize(new Dimension(104, 30));
        clear.addActionListener(e -> {
            CacheStore.clear();
            refreshDynamicLabels();
            statusLabel.setText("Local cache cleared");
            statusLabel.setForeground(GREEN);
        });
        stats.add(clear, BorderLayout.EAST);
        fixRowHeight(stats, 32);
        body.add(stats);
        return card;
    }

    private JPanel buildActionsCard() {
        RoundedPanel card = card("Helper", "Settings apply to the next Morphe request");
        JPanel body = cardBody(card);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        buttons.setOpaque(false);
        RoundButton save = new RoundButton("Save settings", ACCENT, Color.WHITE, 12);
        save.setPreferredSize(new Dimension(144, 36));
        save.addActionListener(e -> {
            try {
                settings.save();
                statusLabel.setText("Settings saved");
                statusLabel.setForeground(GREEN);
            } catch (IOException error) {
                statusLabel.setText("Could not save: " + error.getMessage());
                statusLabel.setForeground(new Color(0xFF8A8A));
            }
        });
        buttons.add(save);
        buttons.add(Box.createHorizontalStrut(8));
        RoundButton register = new RoundButton("Register helper", ROW, TEXT, 12);
        register.setPreferredSize(new Dimension(144, 36));
        register.addActionListener(e -> {
            try {
                Registration.registerRunningJar();
                registered = true;
                statusLabel.setText("Helper registered with Morphe");
                statusLabel.setForeground(GREEN);
                refreshDynamicLabels();
            } catch (Exception error) {
                statusLabel.setText(HelperOutput.cleanMessage(error.getMessage()) == null
                        ? "Registration failed" : error.getMessage());
                statusLabel.setForeground(new Color(0xFF8A8A));
            }
        });
        buttons.add(register);
        fixRowHeight(buttons, 36);
        body.add(buttons);
        body.add(Box.createVerticalStrut(8));

        JPanel secondRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        secondRow.setOpaque(false);
        RoundButton folder = new RoundButton("Open data folder", ROW, TEXT, 12);
        folder.setPreferredSize(new Dimension(144, 32));
        folder.addActionListener(e -> openDataFolder());
        secondRow.add(folder);
        fixRowHeight(secondRow, 32);
        body.add(secondRow);
        body.add(Box.createVerticalStrut(10));
        statusLabel.setForeground(MUTED);
        statusLabel.setFont(font(Font.PLAIN, 11));
        body.add(statusLabel);
        return card;
    }

    private JComponent buildFooter() {
        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(0x1B2A44)),
                BorderFactory.createEmptyBorder(8, 24, 8, 24)));
        JLabel left = new JLabel("Morphe helper protocol v1  ·  ID "
                + Registration.ID + "  ·  Unofficial community helper");
        left.setForeground(new Color(0x7E93B4));
        left.setFont(font(Font.PLAIN, 11));
        JLabel right = new JLabel("Data: " + dataPathText());
        right.setForeground(new Color(0x7E93B4));
        right.setFont(font(Font.PLAIN, 11));
        footer.add(left, BorderLayout.WEST);
        footer.add(right, BorderLayout.EAST);
        return footer;
    }

    private String dataPathText() {
        if (!redactDataPath) {
            return HelperPaths.dataDir().getAbsolutePath();
        }
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            return "%APPDATA%\\MorpheDownloadHelperDesktop";
        }
        if (os.contains("mac")) {
            return "~/Library/Application Support/MorpheDownloadHelperDesktop";
        }
        return "$XDG_CONFIG_HOME/morphe-download-helper-desktop";
    }

    private RoundedPanel card(String titleText, String subtitleText) {
        RoundedPanel card = new RoundedPanel(CARD, 16, true);
        card.setLayout(new BorderLayout());
        card.setBorder(BorderFactory.createEmptyBorder(15, 18, 14, 18));
        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(titleText);
        title.setForeground(TEXT);
        title.setFont(font(Font.BOLD, 15));
        JLabel subtitle = new JLabel(subtitleText);
        subtitle.setForeground(MUTED);
        subtitle.setFont(font(Font.PLAIN, 11));
        heading.add(title);
        heading.add(Box.createVerticalStrut(3));
        heading.add(subtitle);
        card.add(heading, BorderLayout.NORTH);
        return card;
    }

    private JPanel cardBody(RoundedPanel card) {
        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 0));
        card.add(body, BorderLayout.CENTER);
        return body;
    }

    private interface ToggleCallback {
        void changed(boolean enabled);
    }

    private void addToggleRow(JPanel body, String titleText, String descText,
                              boolean selected, ToggleCallback callback) {
        JPanel row = new JPanel(new BorderLayout(10, 0));
        row.setOpaque(false);
        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(titleText);
        title.setForeground(TEXT);
        title.setFont(font(Font.BOLD, 12));
        JLabel desc = new JLabel(descText);
        desc.setForeground(MUTED);
        desc.setFont(font(Font.PLAIN, 11));
        text.add(title);
        text.add(Box.createVerticalStrut(2));
        text.add(desc);
        row.add(text, BorderLayout.CENTER);
        ToggleSwitch toggle = new ToggleSwitch(selected);
        toggle.addActionListener(e -> {
            callback.changed(toggle.isSelected());
            toggle.repaint();
        });
        row.add(toggle, BorderLayout.EAST);
        fixRowHeight(row, 38);
        body.add(row);
    }

    private void changeConnections(int delta) {
        settings.maxConnections = HelperSettings.clampConnections(
                settings.maxConnections + delta);
        refreshDynamicLabels();
        saveSilently();
    }

    private void refreshDynamicLabels() {
        connectionsValue.setText(String.valueOf(settings.maxConnections));
        CacheStore.Stats stats = CacheStore.stats();
        cacheStats.setText(stats.files + " file" + (stats.files == 1 ? "" : "s")
                + "  ·  " + formatBytes(stats.bytes));
        if (registerPill != null) {
            registerPill.setState(registered ? "Registered with Morphe" : "Not registered yet",
                    registered ? new Color(0x163E34) : new Color(0x453616),
                    registered ? GREEN : WARN, registered);
        }
    }

    private void saveSilently() {
        try {
            settings.save();
            statusLabel.setText("Settings saved");
            statusLabel.setForeground(GREEN);
        } catch (IOException error) {
            statusLabel.setText("Could not save settings");
            statusLabel.setForeground(new Color(0xFF8A8A));
        }
    }

    private void openDataFolder() {
        try {
            File dir = HelperPaths.dataDir();
            if (!dir.isDirectory() && !dir.mkdirs()) {
                return;
            }
            if (Desktop.isDesktopSupported()) {
                Desktop.getDesktop().open(dir);
            }
        } catch (Exception error) {
            HelperFiles.log("Could not open data folder", error);
        }
    }

    private static void fixRowHeight(JComponent component, int height) {
        component.setPreferredSize(new Dimension(component.getPreferredSize().width, height));
        component.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        component.setMinimumSize(new Dimension(100, height));
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024) {
            return String.format(java.util.Locale.US, "%.1f KB", kb);
        }
        double mb = kb / 1024.0;
        if (mb < 1024) {
            return String.format(java.util.Locale.US, "%.1f MB", mb);
        }
        return String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0);
    }

    private static Font font(int style, float size) {
        return new Font("Segoe UI", style, Math.round(size));
    }

    private static Image loadImage() {
        try {
            URL url = SettingsWindow.class.getResource("/icon.png");
            if (url == null) {
                return null;
            }
            return ImageIO.read(url);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void layoutRecursively(Component component) {
        if (component instanceof Container) {
            Container container = (Container) component;
            container.doLayout();
            for (Component child : container.getComponents()) {
                layoutRecursively(child);
            }
        }
    }

    private static final class RoundedPanel extends JPanel {
        private final Color fill;
        private final int radius;
        private final boolean border;

        RoundedPanel(Color fill, int radius, boolean border) {
            this.fill = fill;
            this.radius = radius;
            this.border = border;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            if (border) {
                g2.setColor(CARD_BORDER);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static final class RoundButton extends JButton {
        private final Color fill;
        private final int radius;

        RoundButton(String text, Color fill, Color foreground, int radius) {
            super(text);
            this.fill = fill;
            this.radius = radius;
            setForeground(foreground);
            setFont(font(Font.BOLD, 12));
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setMargin(new Insets(0, 10, 0, 10));
            setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            Color paint = fill;
            if (!isEnabled()) {
                paint = new Color(fill.getRed(), fill.getGreen(), fill.getBlue(), 90);
            } else if (getModel().isPressed()) {
                paint = fill.darker();
            } else if (getModel().isRollover()) {
                paint = fill.brighter();
            }
            g2.setColor(paint);
            int height = getHeight() - 1;
            g2.fillRoundRect(0, 0, getWidth() - 1, height, radius, radius);
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static final class MiniButton extends JButton {
        MiniButton(String text) {
            super(text);
            setForeground(MUTED);
            setFont(font(Font.BOLD, 12));
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setForeground(MUTED);
            setPreferredSize(new Dimension(26, 26));
            setMinimumSize(new Dimension(26, 26));
            setMaximumSize(new Dimension(26, 26));
            setMargin(new Insets(0, 0, 0, 0));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(isEnabled() ? new Color(0x223553) : new Color(0x18263D));
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
            g2.dispose();
            super.paintComponent(g);
        }

        @Override
        public void setEnabled(boolean enabled) {
            super.setEnabled(enabled);
            setForeground(enabled ? TEXT : new Color(0x566987));
        }
    }

    private static final class ArrowButton extends JButton {
        private final boolean up;

        ArrowButton(boolean up) {
            super();
            this.up = up;
            setFocusable(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(26, 26));
            setMinimumSize(new Dimension(26, 26));
            setMaximumSize(new Dimension(26, 26));
            setMargin(new Insets(0, 0, 0, 0));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(isEnabled() ? new Color(0x223553) : new Color(0x18263D));
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
            g2.setColor(isEnabled() ? TEXT : new Color(0x4F6280));
            int cx = getWidth() / 2;
            int cy = getHeight() / 2;
            int[] xs;
            int[] ys;
            if (up) {
                xs = new int[]{cx, cx - 4, cx + 4};
                ys = new int[]{cy - 4, cy + 3, cy + 3};
            } else {
                xs = new int[]{cx, cx - 4, cx + 4};
                ys = new int[]{cy + 4, cy - 3, cy - 3};
            }
            g2.fillPolygon(xs, ys, 3);
            g2.dispose();
        }
    }

    private static final class ToggleSwitch extends JToggleButton {
        ToggleSwitch(boolean selected) {
            super();
            setSelected(selected);
            setFocusable(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(44, 24));
            setMinimumSize(new Dimension(44, 24));
            setMaximumSize(new Dimension(44, 24));
            addItemListener(e -> repaint());
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            boolean on = isSelected();
            g2.setColor(on ? ACCENT : TRACK_OFF);
            g2.fillRoundRect(0, 2, 44, 20, 20, 20);
            int knobX = on ? 44 - 19 : 3;
            g2.setColor(Color.WHITE);
            g2.fillOval(knobX, 5, 14, 14);
            g2.dispose();
        }
    }

    private static final class CheckSquare extends JToggleButton {
        CheckSquare(boolean selected) {
            super();
            setSelected(selected);
            setFocusable(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(20, 20));
            setMinimumSize(new Dimension(20, 20));
            setMaximumSize(new Dimension(20, 20));
            addItemListener(e -> repaint());
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            boolean on = isSelected();
            if (on) {
                g2.setColor(ACCENT);
                g2.fillRoundRect(0, 2, 16, 16, 5, 5);
                g2.setColor(Color.WHITE);
                g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND,
                        BasicStroke.JOIN_ROUND));
                g2.drawLine(4, 10, 7, 13);
                g2.drawLine(7, 13, 12, 7);
            } else {
                g2.setColor(new Color(0x314665));
                g2.setStroke(new BasicStroke(1.4f));
                g2.drawRoundRect(0, 2, 15, 15, 5, 5);
            }
            g2.dispose();
        }
    }

    private static final class Pill extends JComponent {
        private String text;
        private Color fill;
        private Color foreground;
        private boolean dot;

        Pill(String text, Color fill, Color foreground, boolean dot) {
            setState(text, fill, foreground, dot);
            setFont(font(Font.BOLD, 11));
        }

        void setState(String text, Color fill, Color foreground, boolean dot) {
            this.text = text;
            this.fill = fill;
            this.foreground = foreground;
            this.dot = dot;
            revalidate();
            repaint();
        }

        @Override
        public Dimension getPreferredSize() {
            int textWidth = getFontMetrics(getFont()).stringWidth(text);
            return new Dimension(textWidth + (dot ? 44 : 24), 28);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(fill);
            g2.fillRoundRect(0, 0, getWidth(), getHeight() - 1, 14, 14);
            int x = 12;
            if (dot) {
                g2.setColor(foreground);
                g2.fillOval(11, 10, 7, 7);
                x = 24;
            }
            g2.setColor(foreground);
            g2.setFont(getFont());
            int baseline = (getHeight() - g2.getFontMetrics().getHeight()) / 2
                    + g2.getFontMetrics().getAscent();
            g2.drawString(text, x, baseline);
            g2.dispose();
        }
    }
}
