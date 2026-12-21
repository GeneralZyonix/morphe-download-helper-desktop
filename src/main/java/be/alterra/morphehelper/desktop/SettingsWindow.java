package be.alterra.morphehelper.desktop;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JPopupMenu;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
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
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionListener;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/** Desktop application window for helper status, sources, themes, cache, and downloads. */
final class SettingsWindow {

    private static final int WINDOW_WIDTH = 1000;
    private static final int WINDOW_HEIGHT = 720;
    private static final int MIN_WIDTH = 1000;
    private static final int MIN_HEIGHT = 700;

    private final HelperSettings settings;
    private final ThemePalette palette;
    private final boolean redactDataPath;
    private final JFrame frame;
    private final JPanel root;
    private final JPanel sourceList;
    private final JLabel cacheStats;
    private final JLabel cacheAgeValue;
    private final JLabel cacheSizeValue;
    private final JLabel statusLabel;
    private final JLabel connectionsValue;
    private final List<JComponent> gatedControls = new ArrayList<>();
    private Pill registerPill;
    private JButton registerButton;
    private Image appIcon;
    private boolean registered;
    private String pendingStatus;

    private SettingsWindow(HelperSettings settings, boolean redactDataPath) {
        this(settings, redactDataPath, null, null);
    }

    private SettingsWindow(HelperSettings settings, boolean redactDataPath,
                           JFrame frame, String initialStatus) {
        this.settings = settings;
        Messages.configure(settings.uiLanguage);
        this.palette = ThemePalette.from(settings);
        this.redactDataPath = redactDataPath;
        this.frame = frame;
        this.pendingStatus = initialStatus;
        this.registered = Registration.registrationFile().isFile();
        this.appIcon = loadImage();
        this.cacheStats = new JLabel();
        this.cacheAgeValue = new JLabel();
        this.cacheSizeValue = new JLabel();
        this.statusLabel = new JLabel();
        this.connectionsValue = new JLabel();
        this.root = new JPanel(new BorderLayout());
        root.setBackground(palette.bgTop);
        root.setPreferredSize(new Dimension(WINDOW_WIDTH, WINDOW_HEIGHT));
        root.add(buildHeader(), BorderLayout.NORTH);

        JPanel center = new JPanel(new BorderLayout(0, 10));
        center.setOpaque(false);
        center.setBorder(BorderFactory.createEmptyBorder(14, 22, 12, 22));

        JPanel content = new JPanel(new GridBagLayout());
        content.setOpaque(false);

        sourceList = new JPanel();
        sourceList.setOpaque(false);
        sourceList.setLayout(new BoxLayout(sourceList, BoxLayout.Y_AXIS));
        JPanel sourcesCard = buildSourcesCard();
        sourcesCard.setPreferredSize(new Dimension(566, 500));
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
        JPanel aboutCard = buildAboutCard();
        lockCardHeight(downloadsCard);
        lockCardHeight(cacheCard);
        lockCardHeight(aboutCard);
        right.add(downloadsCard);
        right.add(Box.createVerticalStrut(12));
        right.add(cacheCard);
        right.add(Box.createVerticalStrut(12));
        right.add(aboutCard);
        right.add(Box.createVerticalGlue());
        GridBagConstraints rightConstraints = new GridBagConstraints();
        rightConstraints.gridx = 1;
        rightConstraints.gridy = 0;
        rightConstraints.weightx = 0.4;
        rightConstraints.weighty = 1.0;
        rightConstraints.fill = GridBagConstraints.BOTH;
        rightConstraints.insets = new Insets(0, 9, 0, 0);
        content.add(right, rightConstraints);

        center.add(content, BorderLayout.CENTER);
        center.add(buildActionBar(), BorderLayout.SOUTH);
        root.add(center, BorderLayout.CENTER);
        root.add(buildFooter(), BorderLayout.SOUTH);

        rebuildSources();
        applyGating();
        refreshDynamicLabels();
        if (initialStatus != null) {
            statusLabel.setText(initialStatus);
            statusLabel.setForeground(palette.green);
        }
    }

    private static void lockCardHeight(JPanel card) {
        Dimension preferred = card.getPreferredSize();
        card.setMaximumSize(new Dimension(Integer.MAX_VALUE, preferred.height));
    }

    static void open(HelperSettings settings) {
        if (GraphicsEnvironment.isHeadless()) {
            HelperFiles.log("No display available; use --register or --morphe-request");
            return;
        }
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Morphe Download Helper Desktop");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            SettingsWindow window = new SettingsWindow(settings, false, frame, null);
            frame.setContentPane(window.root);
            frame.setResizable(true);
            frame.pack();
            frame.setMinimumSize(new Dimension(MIN_WIDTH, MIN_HEIGHT));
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

    private void rebuildUi(String status) {
        if (frame == null) {
            return;
        }
        SettingsWindow fresh = new SettingsWindow(settings, redactDataPath, frame, status);
        frame.setContentPane(fresh.root);
        frame.revalidate();
        frame.repaint();
    }

    private JComponent buildHeader() {
        JPanel header = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setPaint(new GradientPaint(0, 0, palette.headerTop,
                        getWidth(), getHeight(), palette.headerBottom));
                g2.fillRect(0, 0, getWidth(), getHeight());
                g2.setColor(palette.border);
                g2.drawLine(0, getHeight() - 1, getWidth(), getHeight() - 1);
                g2.dispose();
            }
        };
        header.setOpaque(false);
        header.setBorder(BorderFactory.createEmptyBorder(18, 24, 18, 24));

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
                    g2.setColor(palette.primaryStart);
                    g2.fill(clip);
                    g2.setColor(ThemePalette.contrastText(palette.primaryStart));
                    g2.setFont(font(Font.BOLD, 26));
                    g2.drawString("M", 18, 39);
                }
                g2.setClip(null);
                g2.setColor(ThemePalette.mix(palette.primaryStart, palette.text, 0.25));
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
        JLabel title = new JLabel(Messages.t("app.title"));
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 24));
        JLabel subtitle = new JLabel(Messages.t("app.subtitle"));
        subtitle.setForeground(palette.light
                ? ThemePalette.mix(palette.text, palette.muted, 0.25) : palette.muted);
        subtitle.setFont(font(Font.PLAIN, 13));
        titles.add(title);
        titles.add(Box.createVerticalStrut(5));
        titles.add(subtitle);
        left.add(titles);
        header.add(left, BorderLayout.WEST);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        Color registeredBg = ThemePalette.mix(palette.cardTop, palette.green, 0.20);
        Color registeredFg = palette.light ? palette.green : palette.green;
        if (registered) {
            registerPill = new Pill(palette, Messages.t("header.registered"),
                    registeredBg, registeredFg, true);
        } else {
            registerPill = new Pill(palette, Messages.t("header.unregistered"),
                    palette.warnBg, palette.warnTitle, false);
        }
        right.add(registerPill);
        right.add(new Pill(palette, "v" + BuildInfo.version(),
                palette.secondary, palette.accentText, false));
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JPanel buildSourcesCard() {
        RoundedPanel card = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 18, true);
        card.setLayout(new BorderLayout());
        card.setBorder(BorderFactory.createEmptyBorder(16, 20, 14, 20));
        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(Messages.t("sources.title"));
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 17));
        JLabel hint = new JLabel(Messages.t("sources.hint"));
        hint.setForeground(palette.muted);
        hint.setFont(font(Font.PLAIN, 12));
        heading.add(title);
        heading.add(Box.createVerticalStrut(4));
        heading.add(hint);
        heading.add(Box.createVerticalStrut(12));
        card.add(heading, BorderLayout.NORTH);
        card.add(sourceList, BorderLayout.CENTER);
        JLabel note = new JLabel(Messages.t("sources.note"));
        note.setForeground(palette.footer);
        note.setFont(font(Font.PLAIN, 11));
        note.setBorder(BorderFactory.createEmptyBorder(8, 2, 0, 0));
        card.add(note, BorderLayout.SOUTH);
        return card;
    }

    private void rebuildSources() {
        sourceList.removeAll();
        for (int i = 0; i < settings.sourceOrder.size(); i++) {
            String key = settings.sourceOrder.get(i);
            final int index = i;
            RoundedPanel row = new RoundedPanel(palette.row, palette.row,
                    palette.border, 12, false);
            row.setLayout(new BorderLayout(10, 0));
            row.setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 8));
            row.setPreferredSize(new Dimension(520, 48));
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 48));

            CheckSquare check = new CheckSquare(settings.isSourceEnabled(key), palette);
            check.setEnabled(registered);
            check.addActionListener(e -> {
                settings.setSourceEnabled(key, check.isSelected());
                saveSilently();
            });
            row.add(check, BorderLayout.WEST);

            JPanel text = new JPanel();
            text.setOpaque(false);
            text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
            JLabel name = new JLabel(HelperSettings.displayName(key));
            name.setForeground(registered ? palette.text : palette.muted);
            name.setFont(font(Font.BOLD, 13));
            JLabel desc = new JLabel(HelperSettings.description(key));
            desc.setForeground(registered ? palette.muted : palette.disabledText);
            desc.setFont(font(Font.PLAIN, 11));
            text.add(name);
            text.add(Box.createVerticalStrut(2));
            text.add(desc);
            row.add(text, BorderLayout.CENTER);

            JPanel arrows = new JPanel();
            arrows.setOpaque(false);
            arrows.setLayout(new BoxLayout(arrows, BoxLayout.X_AXIS));
            ArrowButton up = new ArrowButton(true, palette);
            up.setEnabled(registered && index > 0);
            up.addActionListener(e -> {
                settings.moveSource(key, -1);
                rebuildSources();
                saveSilently();
            });
            ArrowButton down = new ArrowButton(false, palette);
            down.setEnabled(registered && index < settings.sourceOrder.size() - 1);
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
            sourceList.add(Box.createVerticalStrut(5));
        }
        sourceList.revalidate();
        sourceList.repaint();
    }

    private JPanel buildAboutCard() {
        RoundedPanel card = card(Messages.t("about.title"), null);
        JPanel body = cardBody(card);
        JLabel line1 = new JLabel(Messages.t("about.line1"));
        line1.setForeground(palette.muted);
        line1.setFont(font(Font.PLAIN, 11));
        JLabel line2 = new JLabel(Messages.t("about.line2"));
        line2.setForeground(palette.muted);
        line2.setFont(font(Font.PLAIN, 11));
        body.add(line1);
        body.add(Box.createVerticalStrut(3));
        body.add(line2);
        return card;
    }

    private void showAppearanceDialog() {
        new AppearanceDialog(frame, settings,
                () -> rebuildUi(Messages.t("status.appearanceUpdated"))).show();
    }

    private void showGeneralSettingsDialog() {
        JDialog dialog = new JDialog(frame, Messages.t("general.title"), true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(palette.bgTop);
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        RoundedPanel card = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 16, true);
        card.setLayout(new BorderLayout());
        card.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));

        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(Messages.t("general.title"));
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 17));
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel subtitle = new JLabel(Messages.t("general.subtitle"));
        subtitle.setForeground(palette.muted);
        subtitle.setFont(font(Font.PLAIN, 11));
        subtitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        heading.add(title);
        heading.add(Box.createVerticalStrut(3));
        heading.add(subtitle);
        heading.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
        card.add(heading, BorderLayout.NORTH);

        JTabbedPane tabs = new JTabbedPane();
        tabs.setFont(font(Font.BOLD, 12));
        tabs.setBackground(palette.cardTop);
        tabs.setForeground(palette.text);

        JPanel generalTab = new JPanel();
        generalTab.setBackground(palette.cardTop);
        generalTab.setLayout(new BoxLayout(generalTab, BoxLayout.Y_AXIS));
        generalTab.setBorder(BorderFactory.createEmptyBorder(12, 4, 8, 4));

        JLabel section = new JLabel(Messages.t("general.vtSection"));
        section.setForeground(palette.accentText);
        section.setFont(font(Font.BOLD, 12));
        section.setAlignmentX(Component.LEFT_ALIGNMENT);
        generalTab.add(section);
        JLabel explain = new JLabel("<html><body style='width: 470px'>"
                + Messages.t("general.vtExplain") + "</body></html>");
        explain.setForeground(palette.muted);
        explain.setFont(font(Font.PLAIN, 11));
        explain.setAlignmentX(Component.LEFT_ALIGNMENT);
        generalTab.add(explain);
        generalTab.add(Box.createVerticalStrut(8));

        final ToggleSwitch[] enableToggle = new ToggleSwitch[1];
        final ToggleSwitch[] uploadToggle = new ToggleSwitch[1];
        JPanel enableRow = new JPanel(new BorderLayout(10, 0));
        enableRow.setOpaque(false);
        enableRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel enableText = new JPanel();
        enableText.setOpaque(false);
        enableText.setLayout(new BoxLayout(enableText, BoxLayout.Y_AXIS));
        JLabel enableTitle = new JLabel(Messages.t("general.vtEnable"));
        enableTitle.setForeground(palette.text);
        enableTitle.setFont(font(Font.BOLD, 12));
        JLabel enableDesc = new JLabel(Messages.t("general.vtEnableDesc"));
        enableDesc.setForeground(palette.muted);
        enableDesc.setFont(font(Font.PLAIN, 10.5f));
        enableText.add(enableTitle);
        enableText.add(Box.createVerticalStrut(1));
        enableText.add(enableDesc);
        enableRow.add(enableText, BorderLayout.CENTER);
        enableToggle[0] = new ToggleSwitch(settings.virusTotalEnabled, palette);
        enableRow.add(enableToggle[0], BorderLayout.EAST);
        fixRowHeight(enableRow, 40);
        generalTab.add(enableRow);
        generalTab.add(Box.createVerticalStrut(6));

        JPanel keyRow = new JPanel(new BorderLayout(8, 0));
        keyRow.setOpaque(false);
        keyRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel keyLabel = new JLabel(Messages.t("general.vtKey"));
        keyLabel.setForeground(palette.muted);
        keyLabel.setFont(font(Font.PLAIN, 12));
        keyRow.add(keyLabel, BorderLayout.WEST);
        JPasswordField keyField = new JPasswordField(settings.virusTotalApiKey);
        keyField.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        keyField.setForeground(palette.text);
        keyField.setCaretColor(palette.text);
        keyField.setBackground(palette.secondary);
        keyField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(palette.border),
                BorderFactory.createEmptyBorder(4, 6, 4, 6)));
        keyField.setToolTipText(Messages.t("general.vtStorage"));
        keyRow.add(keyField, BorderLayout.CENTER);
        fixRowHeight(keyRow, 30);
        generalTab.add(keyRow);
        generalTab.add(Box.createVerticalStrut(8));

        JPanel uploadRow = new JPanel(new BorderLayout(10, 0));
        uploadRow.setOpaque(false);
        uploadRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel uploadText = new JPanel();
        uploadText.setOpaque(false);
        uploadText.setLayout(new BoxLayout(uploadText, BoxLayout.Y_AXIS));
        JLabel uploadTitle = new JLabel(Messages.t("general.vtUpload"));
        uploadTitle.setForeground(palette.text);
        uploadTitle.setFont(font(Font.BOLD, 12));
        JLabel uploadDesc = new JLabel(Messages.t("general.vtUploadDesc"));
        uploadDesc.setForeground(palette.muted);
        uploadDesc.setFont(font(Font.PLAIN, 10.5f));
        uploadText.add(uploadTitle);
        uploadText.add(Box.createVerticalStrut(1));
        uploadText.add(uploadDesc);
        uploadRow.add(uploadText, BorderLayout.CENTER);
        uploadToggle[0] = new ToggleSwitch(settings.virusTotalUploadUnknown, palette);
        uploadRow.add(uploadToggle[0], BorderLayout.EAST);
        fixRowHeight(uploadRow, 40);
        generalTab.add(uploadRow);
        generalTab.add(Box.createVerticalStrut(6));

        JLabel note = new JLabel(Messages.t("general.vtNote"));
        note.setForeground(palette.footer);
        note.setFont(font(Font.PLAIN, 11));
        note.setAlignmentX(Component.LEFT_ALIGNMENT);
        generalTab.add(note);
        generalTab.add(Box.createVerticalStrut(4));
        JLabel storageNote = new JLabel(Messages.t("general.vtStorage"));
        storageNote.setForeground(palette.footer);
        storageNote.setFont(font(Font.PLAIN, 11));
        storageNote.setAlignmentX(Component.LEFT_ALIGNMENT);
        generalTab.add(storageNote);
        generalTab.add(Box.createVerticalStrut(12));

        JPanel languageHeader = new JPanel();
        languageHeader.setOpaque(false);
        languageHeader.setLayout(new BoxLayout(languageHeader, BoxLayout.Y_AXIS));
        languageHeader.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel languageTitle = new JLabel(Messages.t("general.language"));
        languageTitle.setForeground(palette.text);
        languageTitle.setFont(font(Font.BOLD, 12));
        JLabel languageDesc = new JLabel(Messages.t("general.languageDesc"));
        languageDesc.setForeground(palette.muted);
        languageDesc.setFont(font(Font.PLAIN, 10.5f));
        languageHeader.add(languageTitle);
        languageHeader.add(Box.createVerticalStrut(1));
        languageHeader.add(languageDesc);
        generalTab.add(languageHeader);
        generalTab.add(Box.createVerticalStrut(6));
        JComboBox<String> languageBox = new JComboBox<>();
        for (String code : Messages.LANGUAGES) {
            languageBox.addItem(Messages.languageLabel(code));
        }
        languageBox.setSelectedIndex(Math.max(0,
                Messages.LANGUAGES.indexOf(HelperSettings.normalizeLanguage(settings.uiLanguage))));
        languageBox.setBackground(palette.secondary);
        languageBox.setForeground(palette.text);
        languageBox.setFont(font(Font.PLAIN, 12));
        languageBox.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        languageBox.setAlignmentX(Component.LEFT_ALIGNMENT);
        generalTab.add(languageBox);
        tabs.addTab(Messages.t("general.tab.general"), generalTab);

        JPanel sourcesTab = new JPanel();
        sourcesTab.setBackground(palette.cardTop);
        sourcesTab.setLayout(new BoxLayout(sourcesTab, BoxLayout.Y_AXIS));
        sourcesTab.setBorder(BorderFactory.createEmptyBorder(12, 4, 8, 4));

        JLabel manualTitle = new JLabel(Messages.t("general.manual.title"));
        manualTitle.setForeground(palette.accentText);
        manualTitle.setFont(font(Font.BOLD, 12));
        manualTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        sourcesTab.add(manualTitle);
        JLabel manualDesc = new JLabel("<html><body style='width: 470px'>"
                + Messages.t("general.manual.desc") + "</body></html>");
        manualDesc.setForeground(palette.muted);
        manualDesc.setFont(font(Font.PLAIN, 11));
        manualDesc.setAlignmentX(Component.LEFT_ALIGNMENT);
        sourcesTab.add(manualDesc);
        sourcesTab.add(Box.createVerticalStrut(6));
        JTextArea manualArea = themedTextArea();
        manualArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        manualArea.setText(String.join("\n", settings.manualLinks));
        JScrollPane manualScroll = new JScrollPane(manualArea);
        manualScroll.setPreferredSize(new Dimension(490, 86));
        manualScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 86));
        manualScroll.setBorder(BorderFactory.createLineBorder(palette.border));
        manualScroll.getViewport().setBackground(palette.secondary);
        manualScroll.setAlignmentX(Component.LEFT_ALIGNMENT);
        sourcesTab.add(manualScroll);
        sourcesTab.add(Box.createVerticalStrut(12));

        JLabel githubTitle = new JLabel(Messages.t("general.github.title"));
        githubTitle.setForeground(palette.accentText);
        githubTitle.setFont(font(Font.BOLD, 12));
        githubTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        sourcesTab.add(githubTitle);
        sourcesTab.add(Box.createVerticalStrut(4));

        JPanel tokenRow = new JPanel(new BorderLayout(8, 0));
        tokenRow.setOpaque(false);
        tokenRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel tokenLabel = new JLabel(Messages.t("general.githubToken"));
        tokenLabel.setForeground(palette.muted);
        tokenLabel.setFont(font(Font.PLAIN, 12));
        tokenRow.add(tokenLabel, BorderLayout.WEST);
        JPasswordField githubTokenField = new JPasswordField(settings.githubToken);
        githubTokenField.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        githubTokenField.setForeground(palette.text);
        githubTokenField.setCaretColor(palette.text);
        githubTokenField.setBackground(palette.secondary);
        githubTokenField.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(palette.border),
                BorderFactory.createEmptyBorder(4, 6, 4, 6)));
        githubTokenField.setToolTipText(Messages.t("general.githubTokenDesc"));
        tokenRow.add(githubTokenField, BorderLayout.CENTER);
        fixRowHeight(tokenRow, 30);
        sourcesTab.add(tokenRow);
        sourcesTab.add(Box.createVerticalStrut(3));
        JLabel tokenDesc = new JLabel(Messages.t("general.githubTokenDesc"));
        tokenDesc.setForeground(palette.footer);
        tokenDesc.setFont(font(Font.PLAIN, 11));
        tokenDesc.setAlignmentX(Component.LEFT_ALIGNMENT);
        sourcesTab.add(tokenDesc);
        sourcesTab.add(Box.createVerticalStrut(8));

        JLabel pinnedLabel = new JLabel(Messages.t("general.githubPinned"));
        pinnedLabel.setForeground(palette.text);
        pinnedLabel.setFont(font(Font.BOLD, 12));
        pinnedLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        sourcesTab.add(pinnedLabel);
        JLabel pinnedDesc = new JLabel("<html><body style='width: 470px'>"
                + Messages.t("general.githubPinnedDesc") + "</body></html>");
        pinnedDesc.setForeground(palette.muted);
        pinnedDesc.setFont(font(Font.PLAIN, 11));
        pinnedDesc.setAlignmentX(Component.LEFT_ALIGNMENT);
        sourcesTab.add(pinnedDesc);
        sourcesTab.add(Box.createVerticalStrut(6));
        JTextArea pinnedArea = themedTextArea();
        pinnedArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        pinnedArea.setText(String.join("\n", settings.githubPinnedRepos));
        JScrollPane pinnedScroll = new JScrollPane(pinnedArea);
        pinnedScroll.setPreferredSize(new Dimension(490, 86));
        pinnedScroll.setMaximumSize(new Dimension(Integer.MAX_VALUE, 86));
        pinnedScroll.setBorder(BorderFactory.createLineBorder(palette.border));
        pinnedScroll.getViewport().setBackground(palette.secondary);
        pinnedScroll.setAlignmentX(Component.LEFT_ALIGNMENT);
        sourcesTab.add(pinnedScroll);
        tabs.addTab(Messages.t("general.tab.sources"), sourcesTab);

        tabs.setPreferredSize(new Dimension(520, 360));
        card.add(tabs, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new BorderLayout());
        buttons.setOpaque(false);
        buttons.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        JLabel dialogStatus = new JLabel(" ");
        dialogStatus.setForeground(palette.muted);
        dialogStatus.setFont(font(Font.PLAIN, 11));
        buttons.add(dialogStatus, BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actions.setOpaque(false);
        RoundButton save = new RoundButton(Messages.t("common.save"), palette.primaryStart,
                ThemePalette.contrastText(palette.primaryStart), 10, palette);
        save.setPreferredSize(new Dimension(buttonWidth(Messages.t("common.save"), 92, 34), 30));
        save.addActionListener(e -> {
            String previousLanguage = settings.uiLanguage;
            settings.virusTotalEnabled = enableToggle[0].isSelected();
            settings.virusTotalApiKey = new String(keyField.getPassword()).trim();
            settings.virusTotalUploadUnknown = uploadToggle[0].isSelected();
            int languageIndex = languageBox.getSelectedIndex();
            settings.uiLanguage = HelperSettings.normalizeLanguage(
                    languageIndex >= 0 && languageIndex < Messages.LANGUAGES.size()
                            ? Messages.LANGUAGES.get(languageIndex) : "system");
            settings.manualLinks.clear();
            settings.manualLinks.addAll(HelperSettings.parseManualLinks(manualArea.getText()));
            settings.githubToken = new String(githubTokenField.getPassword()).trim();
            settings.githubPinnedRepos.clear();
            settings.githubPinnedRepos.addAll(
                    HelperSettings.parsePinnedRepos(pinnedArea.getText()));
            Messages.configure(settings.uiLanguage);
            try {
                settings.save();
                boolean missingKey = settings.virusTotalEnabled
                        && !settings.hasVirusTotalKey();
                String message = missingKey
                        ? Messages.t("status.generalMissingKey")
                        : Messages.t("status.generalSaved");
                dialogStatus.setText(message);
                dialogStatus.setForeground(missingKey ? palette.warnTitle : palette.green);
                if (!missingKey) {
                    dialog.dispose();
                    if (!settings.uiLanguage.equals(previousLanguage)) {
                        rebuildUi(message);
                    } else if (statusLabel != null) {
                        statusLabel.setText(message);
                        statusLabel.setForeground(palette.green);
                    }
                } else if (statusLabel != null) {
                    statusLabel.setText(message);
                    statusLabel.setForeground(palette.warnTitle);
                }
            } catch (IOException error) {
                dialogStatus.setText(Messages.t("status.saveSettingsFailed"));
                dialogStatus.setForeground(palette.red);
            }
        });
        actions.add(save);
        RoundButton close = new RoundButton(Messages.t("common.close"), palette.row, palette.text, 10, palette);
        close.setPreferredSize(new Dimension(buttonWidth(Messages.t("common.close"), 92, 34), 30));
        close.addActionListener(e -> dialog.dispose());
        actions.add(close);
        buttons.add(actions, BorderLayout.EAST);
        card.add(buttons, BorderLayout.SOUTH);

        root.add(card, BorderLayout.CENTER);
        dialog.setContentPane(root);
        dialog.pack();
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    private void showInstallerDialog() {
        JDialog dialog = new JDialog(frame, Messages.t("install.title"), true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(palette.bgTop);
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        RoundedPanel card = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 16, true);
        card.setLayout(new BorderLayout());
        card.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(Messages.t("install.title"));
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 17));
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel explain = new JLabel("<html><body style='width: 440px'>"
                + escapeHtml(Messages.t("install.explain")) + "</body></html>");
        explain.setForeground(palette.muted);
        explain.setFont(font(Font.PLAIN, 11));
        explain.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel pathLabel = new JLabel("<html><body style='width: 440px'><b>"
                + escapeHtml(Messages.t("install.folder")) + "</b> "
                + escapeHtml(AppInstaller.installDir().getAbsolutePath()) + "</body></html>");
        pathLabel.setForeground(palette.accentText);
        pathLabel.setFont(font(Font.PLAIN, 11));
        pathLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(title);
        body.add(Box.createVerticalStrut(8));
        body.add(explain);
        body.add(Box.createVerticalStrut(6));
        body.add(pathLabel);
        body.add(Box.createVerticalStrut(10));

        final ToggleSwitch[] shortcutToggle = new ToggleSwitch[1];
        JPanel shortcutRow = new JPanel(new BorderLayout(10, 0));
        shortcutRow.setOpaque(false);
        shortcutRow.setAlignmentX(Component.LEFT_ALIGNMENT);
        JPanel shortcutText = new JPanel();
        shortcutText.setOpaque(false);
        shortcutText.setLayout(new BoxLayout(shortcutText, BoxLayout.Y_AXIS));
        JLabel shortcutTitle = new JLabel(Messages.t("install.shortcut"));
        shortcutTitle.setForeground(palette.text);
        shortcutTitle.setFont(font(Font.BOLD, 12));
        JLabel shortcutDesc = new JLabel(Messages.t("install.shortcutDesc"));
        shortcutDesc.setForeground(palette.muted);
        shortcutDesc.setFont(font(Font.PLAIN, 10.5f));
        shortcutText.add(shortcutTitle);
        shortcutText.add(Box.createVerticalStrut(1));
        shortcutText.add(shortcutDesc);
        shortcutRow.add(shortcutText, BorderLayout.CENTER);
        shortcutToggle[0] = new ToggleSwitch(true, palette);
        shortcutRow.add(shortcutToggle[0], BorderLayout.EAST);
        fixRowHeight(shortcutRow, 40);
        body.add(shortcutRow);
        body.add(Box.createVerticalStrut(6));

        JLabel status = new JLabel(" ");
        status.setForeground(palette.muted);
        status.setFont(font(Font.PLAIN, 11));
        status.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(status);
        card.add(body, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.setOpaque(false);
        buttons.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        RoundButton install = new RoundButton(Messages.t("common.install"), palette.primaryStart,
                ThemePalette.contrastText(palette.primaryStart), 10, palette);
        install.setPreferredSize(new Dimension(buttonWidth(Messages.t("common.install"), 104, 34), 30));
        install.addActionListener(e -> {
            install.setEnabled(false);
            status.setForeground(palette.muted);
            status.setText(Messages.t("install.installing"));
            try {
                File installed = AppInstaller.installRunningJar(shortcutToggle[0].isSelected());
                status.setForeground(palette.green);
                status.setText(Messages.t("install.installed", installed.getParentFile().getAbsolutePath()));
                if (statusLabel != null) {
                    statusLabel.setText(Messages.t("status.installed", BuildInfo.version()));
                    statusLabel.setForeground(palette.green);
                }
            } catch (Exception error) {
                status.setForeground(palette.red);
                String message = HelperOutput.cleanMessage(error.getMessage());
                status.setText(message == null ? Messages.t("install.failed") : message);
            } finally {
                install.setEnabled(true);
            }
        });
        buttons.add(install);
        RoundButton close = new RoundButton(Messages.t("common.close"), palette.row, palette.text, 10, palette);
        close.setPreferredSize(new Dimension(buttonWidth(Messages.t("common.close"), 92, 34), 30));
        close.addActionListener(e -> dialog.dispose());
        buttons.add(close);
        card.add(buttons, BorderLayout.SOUTH);
        root.add(card, BorderLayout.CENTER);
        dialog.setContentPane(root);
        dialog.pack();
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    private void showUpdateDialog() {
        JDialog dialog = new JDialog(frame, Messages.t("update.title"), true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(palette.bgTop);
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        RoundedPanel card = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 16, true);
        card.setLayout(new BorderLayout());
        card.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(Messages.t("update.title"));
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 17));
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel current = new JLabel(Messages.t("update.current", BuildInfo.version()));
        current.setForeground(palette.muted);
        current.setFont(font(Font.PLAIN, 11));
        current.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel status = new JLabel(Messages.t("update.checking"));
        status.setForeground(palette.accentText);
        status.setFont(font(Font.PLAIN, 12));
        status.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel detail = new JLabel(" ");
        detail.setForeground(palette.muted);
        detail.setFont(font(Font.PLAIN, 11));
        detail.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(title);
        body.add(Box.createVerticalStrut(4));
        body.add(current);
        body.add(Box.createVerticalStrut(10));
        body.add(status);
        body.add(Box.createVerticalStrut(5));
        body.add(detail);
        card.add(body, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.setOpaque(false);
        buttons.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        final UpdateChecker.Release[] found = new UpdateChecker.Release[1];
        final boolean[] busy = {false};
        RoundButton install = new RoundButton(Messages.t("update.install"), palette.primaryStart,
                ThemePalette.contrastText(palette.primaryStart), 10, palette);
        install.setPreferredSize(new Dimension(buttonWidth(Messages.t("update.install"), 142, 34), 30));
        install.setEnabled(false);
        RoundButton page = new RoundButton(Messages.t("update.openPage"), palette.row,
                palette.text, 10, palette);
        page.setPreferredSize(new Dimension(buttonWidth(Messages.t("update.openPage"), 156, 34), 30));
        page.setEnabled(false);
        page.addActionListener(e -> {
            UpdateChecker.Release release = found[0];
            if (release == null || release.htmlUrl.isEmpty()) {
                return;
            }
            try {
                if (Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().browse(new java.net.URI(release.htmlUrl));
                }
            } catch (Exception error) {
                HelperFiles.log("Could not open release page", error);
            }
        });
        install.addActionListener(e -> {
            UpdateChecker.Release release = found[0];
            if (release == null || busy[0]) {
                return;
            }
            busy[0] = true;
            install.setEnabled(false);
            status.setForeground(palette.accentText);
            status.setText(Messages.t("update.downloading", release.version));
            detail.setText(Messages.t("update.verifying"));
            new Thread(() -> {
                try {
                    UpdateChecker checker = new UpdateChecker();
                    File tempDir = new File(HelperPaths.dataDir(), "updates");
                    File jar = checker.downloadAndVerify(release, tempDir,
                            (done, total) -> SwingUtilities.invokeLater(() -> {
                                if (total > 0) {
                                    int percent = (int) Math.min(100,
                                            Math.round(done * 100.0 / total));
                                    status.setText(Messages.t("update.percent",
                                            release.version, percent));
                                }
                            }));
                    File installed = AppInstaller.installJar(jar, release.version,
                            true, false);
                    HelperFiles.log("Update installed: v" + release.version
                            + " jar=" + installed.getAbsolutePath());
                    SwingUtilities.invokeLater(() -> {
                        status.setForeground(palette.green);
                        status.setText(Messages.t("update.installed", release.version));
                        detail.setText(Messages.t("update.installedCopy",
                                installed.getParentFile().getAbsolutePath()));
                        if (statusLabel != null) {
                            statusLabel.setText(Messages.t("status.updateInstalled",
                                    release.version));
                            statusLabel.setForeground(palette.green);
                        }
                        busy[0] = false;
                    });
                } catch (Exception error) {
                    HelperFiles.log("Update download/install failed", error);
                    SwingUtilities.invokeLater(() -> {
                        status.setForeground(palette.red);
                        String message = HelperOutput.cleanMessage(error.getMessage());
                        status.setText(message == null
                                ? Messages.t("update.failed") : message);
                        detail.setText(" ");
                        busy[0] = false;
                        install.setEnabled(true);
                    });
                }
            }, "morphe-helper-update").start();
        });
        buttons.add(page);
        buttons.add(install);
        RoundButton close = new RoundButton(Messages.t("common.close"), palette.row, palette.text, 10, palette);
        close.setPreferredSize(new Dimension(buttonWidth(Messages.t("common.close"), 92, 34), 30));
        close.addActionListener(e -> dialog.dispose());
        buttons.add(close);
        card.add(buttons, BorderLayout.SOUTH);
        root.add(card, BorderLayout.CENTER);
        dialog.setContentPane(root);
        dialog.pack();
        dialog.setLocationRelativeTo(frame);
        new Thread(() -> {
            try {
                UpdateChecker checker = new UpdateChecker();
                UpdateChecker.Release release = checker.checkLatest();
                SwingUtilities.invokeLater(() -> {
                    if (!dialog.isDisplayable()) {
                        return;
                    }
                    if (release == null) {
                        status.setForeground(palette.muted);
                        status.setText(Messages.t("update.none"));
                        return;
                    }
                    found[0] = release;
                    page.setEnabled(!release.htmlUrl.isEmpty());
                    if (UpdateChecker.compareVersions(release.version,
                            BuildInfo.version()) > 0) {
                        status.setForeground(palette.accentText);
                        status.setText(Messages.t("update.available", release.version));
                        detail.setText(Messages.t("update.availableDesc", BuildInfo.version()));
                        install.setEnabled(true);
                    } else {
                        status.setForeground(palette.green);
                        status.setText(Messages.t("update.uptodate", BuildInfo.version()));
                        detail.setText(Messages.t("update.latest", release.tag));
                    }
                });
            } catch (Exception error) {
                HelperFiles.log("Update check failed", error);
                SwingUtilities.invokeLater(() -> {
                    status.setForeground(palette.red);
                    String message = HelperOutput.cleanMessage(error.getMessage());
                    status.setText(message == null
                            ? Messages.t("update.checkFailed") : message);
                });
            }
        }, "morphe-helper-update-check").start();
        dialog.setVisible(true);
    }

    private static String escapeHtml(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private void showShortcutConfirmation() {
        showConfirmDialog(Messages.t("shortcut.title"),
                Messages.t("shortcut.heading"), Messages.t("shortcut.body"),
                Messages.t("shortcut.confirm"), () -> {
                    try {
                        File file = DesktopShortcut.create();
                        statusLabel.setText(Messages.t("status.desktopShortcutCreated", file.getName()));
                        statusLabel.setForeground(palette.green);
                    } catch (Exception error) {
                        statusLabel.setText(HelperOutput.cleanMessage(error.getMessage()) == null
                                ? Messages.t("status.shortcutFailed") : error.getMessage());
                        statusLabel.setForeground(palette.red);
                    }
                });
    }

    private void showMoreMenu(Component invoker) {
        JPopupMenu menu = new JPopupMenu();
        menu.setBackground(palette.cardTop);
        menu.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(palette.border),
                BorderFactory.createEmptyBorder(4, 0, 4, 0)));
        ThemedMenuItem general = new ThemedMenuItem(Messages.t("menu.general"), palette);
        general.addActionListener(e -> showGeneralSettingsDialog());
        ThemedMenuItem appearance = new ThemedMenuItem(Messages.t("menu.appearance"), palette);
        appearance.addActionListener(e -> showAppearanceDialog());
        ThemedMenuItem status = new ThemedMenuItem(Messages.t("menu.sourceStatus"), palette);
        status.addActionListener(e -> showSourceStatusDialog());
        ThemedMenuItem log = new ThemedMenuItem(Messages.t("menu.viewLog"), palette);
        log.addActionListener(e -> showLogDialog());
        ThemedMenuItem inspect = new ThemedMenuItem(Messages.t("menu.inspectApk"), palette);
        inspect.addActionListener(e -> showInspectApkDialog());
        ThemedMenuItem updates = new ThemedMenuItem(Messages.t("menu.updates"), palette);
        updates.addActionListener(e -> showUpdateDialog());
        ThemedMenuItem installer = new ThemedMenuItem(Messages.t("menu.install"), palette);
        installer.addActionListener(e -> showInstallerDialog());
        ThemedMenuItem backup = new ThemedMenuItem(Messages.t("menu.backup"), palette);
        backup.addActionListener(e -> backupSettings());
        ThemedMenuItem restore = new ThemedMenuItem(Messages.t("menu.import"), palette);
        restore.addActionListener(e -> importSettings());
        ThemedMenuItem reset = new ThemedMenuItem(Messages.t("menu.reset"), palette);
        reset.addActionListener(e -> confirmResetSettings());
        ThemedMenuItem shortcut = new ThemedMenuItem(Messages.t("menu.shortcut"), palette);
        shortcut.addActionListener(e -> showShortcutConfirmation());
        ThemedMenuItem folder = new ThemedMenuItem(Messages.t("menu.openData"), palette);
        folder.addActionListener(e -> openDataFolder());
        menu.add(general);
        menu.add(appearance);
        menu.add(status);
        menu.add(log);
        menu.add(inspect);
        menu.add(new ThemedSeparator(palette));
        menu.add(updates);
        menu.add(installer);
        menu.add(new ThemedSeparator(palette));
        menu.add(backup);
        menu.add(restore);
        menu.add(reset);
        menu.add(new ThemedSeparator(palette));
        menu.add(shortcut);
        menu.add(folder);
        Dimension preferred = menu.getPreferredSize();
        menu.show(invoker, invoker.getWidth() - preferred.width,
                -preferred.height - 4);
    }

    private void showSourceStatusDialog() {
        JDialog dialog = new JDialog(frame, Messages.t("source.status.title"), true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(palette.bgTop);
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        RoundedPanel card = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 16, true);
        card.setLayout(new BorderLayout());
        card.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        JLabel title = new JLabel(Messages.t("source.status.title"));
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 16));
        title.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
        card.add(title, BorderLayout.NORTH);
        JTextArea area = themedTextArea();
        area.setEditable(false);
        JScrollPane scroll = new JScrollPane(area);
        scroll.setPreferredSize(new Dimension(620, 360));
        scroll.setBorder(BorderFactory.createLineBorder(palette.border));
        scroll.getViewport().setBackground(palette.cardTop);
        card.add(scroll, BorderLayout.CENTER);
        Runnable refresh = () -> {
            java.util.Map<String, SourceHealth.Entry> snapshot = SourceHealth.snapshot();
            StringBuilder text = new StringBuilder();
            for (String key : settings.sourceOrder) {
                text.append(HelperSettings.displayName(key));
                if (!settings.isSourceEnabled(key)) {
                    text.append("  [").append(Messages.t("source.disabled")).append("]");
                }
                text.append("\n  ")
                        .append(SourceHealth.summary(snapshot.get(key)))
                        .append("\n\n");
            }
            area.setText(text.length() == 0
                    ? Messages.t("source.status.empty") : text.toString());
            area.setCaretPosition(0);
        };
        refresh.run();
        JPanel buttons = new JPanel(new BorderLayout());
        buttons.setOpaque(false);
        buttons.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        RoundButton reset = new RoundButton(Messages.t("source.status.reset"),
                palette.row, palette.text, 10, palette);
        reset.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("source.status.reset"), 124, 34), 30));
        reset.addActionListener(e -> {
            SourceHealth.reset();
            refresh.run();
        });
        buttons.add(reset, BorderLayout.WEST);
        RoundButton close = new RoundButton(Messages.t("common.close"), palette.primaryStart,
                ThemePalette.contrastText(palette.primaryStart), 10, palette);
        close.setPreferredSize(new Dimension(buttonWidth(Messages.t("common.close"), 92, 34), 30));
        close.addActionListener(e -> dialog.dispose());
        buttons.add(close, BorderLayout.EAST);
        card.add(buttons, BorderLayout.SOUTH);
        root.add(card, BorderLayout.CENTER);
        dialog.setContentPane(root);
        dialog.pack();
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    private void showInspectApkDialog() {
        JDialog dialog = new JDialog(frame, Messages.t("inspect.title"), true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(palette.bgTop);
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        RoundedPanel card = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 16, true);
        card.setLayout(new BorderLayout());
        card.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(Messages.t("inspect.title"));
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 16));
        JLabel explain = new JLabel("<html><body style='width: 620px'>"
                + Messages.t("inspect.explain") + "</body></html>");
        explain.setForeground(palette.muted);
        explain.setFont(font(Font.PLAIN, 11));
        explain.setBorder(BorderFactory.createEmptyBorder(3, 0, 8, 0));
        header.add(title);
        header.add(explain);
        card.add(header, BorderLayout.NORTH);
        JTextArea area = themedTextArea();
        area.setEditable(false);
        area.setText(Messages.t("inspect.noFile"));
        JScrollPane scroll = new JScrollPane(area);
        scroll.setPreferredSize(new Dimension(660, 360));
        scroll.setBorder(BorderFactory.createLineBorder(palette.border));
        scroll.getViewport().setBackground(palette.cardTop);
        card.add(scroll, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new BorderLayout());
        buttons.setOpaque(false);
        buttons.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        JLabel status = new JLabel(" ");
        status.setForeground(palette.muted);
        status.setFont(font(Font.PLAIN, 11));
        buttons.add(status, BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        actions.setOpaque(false);
        RoundButton choose = new RoundButton(Messages.t("inspect.choose"),
                palette.primaryStart,
                ThemePalette.contrastText(palette.primaryStart), 10, palette);
        choose.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("inspect.choose"), 132, 34), 30));
        choose.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle(Messages.t("inspect.chooseTitle"));
            if (chooser.showOpenDialog(dialog) != JFileChooser.APPROVE_OPTION) {
                return;
            }
            File file = chooser.getSelectedFile();
            if (file == null || !file.isFile()) {
                return;
            }
            area.setText(buildApkDetails(file));
            area.setCaretPosition(0);
            status.setText(file.getName());
            status.setForeground(palette.green);
        });
        actions.add(choose);
        RoundButton close = new RoundButton(Messages.t("common.close"),
                palette.row, palette.text, 10, palette);
        close.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("common.close"), 92, 34), 30));
        close.addActionListener(e -> dialog.dispose());
        actions.add(close);
        buttons.add(actions, BorderLayout.EAST);
        card.add(buttons, BorderLayout.SOUTH);
        root.add(card, BorderLayout.CENTER);
        dialog.setContentPane(root);
        dialog.pack();
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    private String buildApkDetails(File file) {
        StringBuilder text = new StringBuilder();
        String type = ArchiveInspector.detect(file);
        text.append(Messages.t("inspect.archive",
                type == null ? Messages.t("inspect.unknown") : type)).append("\n");
        try {
            ApkInspector.Metadata meta = ApkInspector.inspect(file, null);
            text.append(Messages.t("inspect.package", meta.packageName)).append("\n");
            text.append(Messages.t("inspect.version", meta.versionName,
                    meta.versionCode)).append("\n");
            text.append(Messages.t("inspect.minSdk", meta.minSdk)).append("\n");
        } catch (Exception error) {
            text.append(Messages.t("inspect.failed",
                    error.getMessage() == null ? Messages.t("inspect.unknown")
                            : error.getMessage())).append("\n");
        }
        text.append(Messages.t("inspect.size", formatBytes(file.length()))).append("\n\n");
        text.append(Messages.t("inspect.checksums")).append("\n");
        text.append(Messages.t("inspect.md5", HelperFiles.md5(file))).append("\n");
        text.append(Messages.t("inspect.sha1", HelperFiles.sha1(file))).append("\n");
        text.append(Messages.t("inspect.sha256", HelperFiles.sha256(file))).append("\n\n");
        text.append(Messages.t("inspect.signature")).append("\n");
        ApkSignatureInspector.SignatureInfo signature =
                ApkSignatureInspector.inspect(file);
        text.append(Messages.t("inspect.verifyStatus",
                signature.verifyStatus.isEmpty() ? Messages.t("inspect.unknown")
                        : signature.verifyStatus)).append("\n");
        if (!signature.error.isEmpty()) {
            text.append(Messages.t("inspect.signatureError",
                    signature.error)).append("\n");
        }
        if (!signature.hasCertificates()) {
            text.append(Messages.t("inspect.unsigned")).append("\n");
        } else {
            for (ApkSignatureInspector.CertificateInfo cert : signature.certificates) {
                text.append(Messages.t("inspect.signer",
                        cert.subject.isEmpty() ? Messages.t("inspect.unknown")
                                : cert.subject)).append("\n");
                text.append("  ").append(Messages.t("inspect.certSha256",
                        cert.sha256.isEmpty() ? Messages.t("inspect.none")
                                : cert.sha256)).append("\n");
                text.append("  ").append(Messages.t("inspect.signAlgorithm",
                        cert.signAlgorithm.isEmpty() ? Messages.t("inspect.unknown")
                                : cert.signAlgorithm)).append("\n");
                if (!cert.validFrom.isEmpty() || !cert.validTo.isEmpty()) {
                    text.append("  ").append(Messages.t("inspect.validity",
                            cert.validFrom.isEmpty() ? Messages.t("inspect.unknown")
                                    : cert.validFrom,
                            cert.validTo.isEmpty() ? Messages.t("inspect.unknown")
                                    : cert.validTo)).append("\n");
                }
            }
        }
        HelperFiles.log("Inspected APK " + file.getAbsolutePath()
                + " type=" + type + " sha256=" + HelperFiles.sha256(file)
                + " signature=" + signature.summary());
        return text.toString();
    }

    private void showLogDialog() {
        JDialog dialog = new JDialog(frame, Messages.t("log.title"), true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(palette.bgTop);
        root.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        RoundedPanel card = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 16, true);
        card.setLayout(new BorderLayout());
        card.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
        JLabel title = new JLabel(Messages.t("log.title"));
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 16));
        JLabel recordsLabel = new JLabel(Messages.t("log.recordsTitle"));
        recordsLabel.setForeground(palette.accentText);
        recordsLabel.setFont(font(Font.BOLD, 11));
        recordsLabel.setBorder(BorderFactory.createEmptyBorder(6, 0, 2, 0));
        JLabel recordsText = new JLabel("<html><body style='width: 690px'>"
                + Messages.t("log.recordsText") + "</body></html>");
        recordsText.setForeground(palette.muted);
        recordsText.setFont(font(Font.PLAIN, 11));
        JLabel privacyLabel = new JLabel("<html><body style='width: 690px'>"
                + Messages.t("log.privacyText") + "</body></html>");
        privacyLabel.setForeground(palette.green);
        privacyLabel.setFont(font(Font.PLAIN, 11));
        privacyLabel.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
        header.add(title);
        header.add(recordsLabel);
        header.add(recordsText);
        header.add(privacyLabel);
        card.add(header, BorderLayout.NORTH);
        JTextArea area = themedTextArea();
        area.setEditable(false);
        JScrollPane scroll = new JScrollPane(area);
        scroll.setPreferredSize(new Dimension(740, 360));
        scroll.setBorder(BorderFactory.createLineBorder(palette.border));
        scroll.getViewport().setBackground(palette.cardTop);
        card.add(scroll, BorderLayout.CENTER);
        Runnable refresh = () -> {
            String text = HelperFiles.readLog();
            area.setText(text.isEmpty() ? Messages.t("log.empty") : text);
            area.setCaretPosition(area.getDocument().getLength());
            HelperFiles.log("Viewed helper log dialog");
        };
        javax.swing.Timer timer = new javax.swing.Timer(1500, e -> {
            String text = HelperFiles.readLog();
            area.setText(text.isEmpty() ? Messages.t("log.empty") : text);
            area.setCaretPosition(area.getDocument().getLength());
        });
        timer.start();
        refresh.run();
        JPanel buttons = new JPanel(new BorderLayout());
        buttons.setOpaque(false);
        buttons.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        JLabel savedLabel = new JLabel(" ");
        savedLabel.setForeground(palette.muted);
        savedLabel.setFont(font(Font.PLAIN, 11));
        JPanel actionButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actionButtons.setOpaque(false);
        RoundButton copy = new RoundButton(Messages.t("log.copy"), palette.row, palette.text, 10, palette);
        copy.setPreferredSize(new Dimension(buttonWidth(Messages.t("log.copy"), 96, 34), 30));
        copy.setToolTipText(Messages.t("log.copy.tip"));
        copy.addActionListener(e -> {
            Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(area.getText()), null);
            savedLabel.setText(Messages.t("log.copied"));
            savedLabel.setForeground(palette.green);
        });
        RoundButton save = new RoundButton(Messages.t("log.save"), palette.row, palette.text, 10, palette);
        save.setPreferredSize(new Dimension(buttonWidth(Messages.t("log.save"), 96, 34), 30));
        save.setToolTipText(Messages.t("log.save.tip"));
        save.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle(Messages.t("log.save.title"));
            String stamp = new java.text.SimpleDateFormat("yyyyMMdd-HHmmss",
                    java.util.Locale.US).format(new java.util.Date());
            chooser.setSelectedFile(new File("morphe-helper-log-" + stamp + ".txt"));
            if (chooser.showSaveDialog(dialog) != JFileChooser.APPROVE_OPTION) {
                return;
            }
            File target = chooser.getSelectedFile();
            if (target == null) {
                return;
            }
            try {
                HelperFiles.writeStringAtomic(target, HelperFiles.readLog());
                savedLabel.setText(Messages.t("log.saved", target.getName()));
                savedLabel.setForeground(palette.green);
            } catch (Exception error) {
                savedLabel.setText(Messages.t("log.saveFailed"));
                savedLabel.setForeground(palette.red);
            }
        });
        RoundButton clear = new RoundButton(Messages.t("log.clear"), palette.row, palette.text, 10, palette);
        clear.setPreferredSize(new Dimension(buttonWidth(Messages.t("log.clear"), 96, 34), 30));
        clear.addActionListener(e -> {
            HelperFiles.clearLog();
            area.setText(Messages.t("log.empty"));
            HelperFiles.log("Helper log cleared from the app");
        });
        RoundButton close = new RoundButton(Messages.t("common.close"), palette.primaryStart,
                ThemePalette.contrastText(palette.primaryStart), 10, palette);
        close.setPreferredSize(new Dimension(buttonWidth(Messages.t("common.close"), 92, 34), 30));
        close.addActionListener(e -> {
            timer.stop();
            dialog.dispose();
        });
        dialog.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                timer.stop();
            }
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                timer.stop();
            }
        });
        actionButtons.add(copy);
        actionButtons.add(save);
        actionButtons.add(clear);
        actionButtons.add(close);
        buttons.add(savedLabel, BorderLayout.CENTER);
        buttons.add(actionButtons, BorderLayout.EAST);
        card.add(buttons, BorderLayout.SOUTH);
        root.add(card, BorderLayout.CENTER);
        dialog.setContentPane(root);
        dialog.pack();
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    private JTextArea themedTextArea() {
        JTextArea area = new JTextArea();
        area.setBackground(palette.secondary);
        area.setForeground(palette.text);
        area.setCaretColor(palette.text);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        area.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        return area;
    }

    private void backupSettings() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(Messages.t("backup.title"));
        chooser.setSelectedFile(new File("morphe-helper-settings.json"));
        if (chooser.showSaveDialog(frame) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File target = chooser.getSelectedFile();
        if (target != null && !target.getName().toLowerCase().endsWith(".json")) {
            target = new File(target.getParentFile(), target.getName() + ".json");
        }
        try {
            HelperFiles.writeStringAtomic(target, settings.toJson());
            statusLabel.setText(Messages.t("status.backupDone", target.getName()));
            statusLabel.setForeground(palette.green);
        } catch (Exception error) {
            statusLabel.setText(Messages.t("status.backupFailed", error.getMessage()));
            statusLabel.setForeground(palette.red);
        }
    }

    private void importSettings() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(Messages.t("import.title"));
        if (chooser.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File source = chooser.getSelectedFile();
        if (source == null || !source.isFile()) {
            return;
        }
        final HelperSettings imported;
        try {
            imported = HelperSettings.parse(HelperFiles.readString(source));
        } catch (Exception error) {
            statusLabel.setText(Messages.t("status.invalidSettings", error.getMessage()));
            statusLabel.setForeground(palette.red);
            return;
        }
        showConfirmDialog(Messages.t("import.confirmTitle"),
                Messages.t("import.confirmHeading"),
                Messages.t("import.confirmBody", source.getName()),
                Messages.t("import.confirmTitle"), () -> {
                    settings.replaceWith(imported);
                    saveSilently();
                    rebuildUi(Messages.t("status.settingsImported"));
                });
    }

    private void confirmResetSettings() {
        showConfirmDialog(Messages.t("reset.confirmTitle"),
                Messages.t("reset.confirmHeading"),
                Messages.t("reset.confirmBody"),
                Messages.t("reset.confirmTitle"), () -> {
                    settings.resetToDefaults();
                    saveSilently();
                    rebuildUi(Messages.t("status.settingsReset"));
                });
    }

    private void showConfirmDialog(String title, String heading, String body,
                                   String confirmText, Runnable onConfirm) {
        JDialog dialog = new JDialog(frame, title, true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);
        JPanel root = new JPanel(new BorderLayout(0, 0));
        root.setBackground(palette.bgTop);
        root.setBorder(BorderFactory.createEmptyBorder(18, 20, 16, 20));
        RoundedPanel card = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 16, true);
        card.setLayout(new BorderLayout());
        card.setBorder(BorderFactory.createEmptyBorder(16, 18, 14, 18));
        JLabel headingLabel = new JLabel(heading);
        headingLabel.setForeground(palette.text);
        headingLabel.setFont(font(Font.BOLD, 16));
        card.add(headingLabel, BorderLayout.NORTH);
        JLabel bodyLabel = new JLabel("<html><body style='width: 330px'>"
                + body.replace("<", "&lt;") + "</body></html>");
        bodyLabel.setForeground(palette.muted);
        bodyLabel.setFont(font(Font.PLAIN, 12));
        bodyLabel.setBorder(BorderFactory.createEmptyBorder(10, 0, 16, 0));
        card.add(bodyLabel, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);
        RoundButton cancel = new RoundButton(Messages.t("common.cancel"), palette.row, palette.text, 10, palette);
        cancel.setPreferredSize(new Dimension(buttonWidth(Messages.t("common.cancel"), 104, 34), 30));
        cancel.addActionListener(e -> dialog.dispose());
        RoundButton confirm = new RoundButton(confirmText, palette.primaryStart,
                ThemePalette.contrastText(palette.primaryStart), 10, palette);
        confirm.setPreferredSize(new Dimension(buttonWidth(confirmText, 142, 34), 30));
        confirm.addActionListener(e -> {
            dialog.dispose();
            onConfirm.run();
        });
        buttons.add(cancel);
        buttons.add(confirm);
        card.add(buttons, BorderLayout.SOUTH);
        root.add(card, BorderLayout.CENTER);
        dialog.setContentPane(root);
        dialog.pack();
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    private JPanel buildDownloadsCard() {
        RoundedPanel card = card(Messages.t("downloads.title"), Messages.t("downloads.subtitle"));
        JPanel body = cardBody(card);
        addToggleRow(body, Messages.t("downloads.multi.title"),
                Messages.t("downloads.multi.desc"),
                settings.multiConnectionDownloads,
                enabled -> {
                    settings.multiConnectionDownloads = enabled;
                    saveSilently();
                });
        body.add(Box.createVerticalStrut(6));

        JPanel stepperRow = new JPanel(new BorderLayout(10, 0));
        stepperRow.setOpaque(false);
        JPanel stepperText = new JPanel();
        stepperText.setOpaque(false);
        stepperText.setLayout(new BoxLayout(stepperText, BoxLayout.Y_AXIS));
        JLabel label = new JLabel(Messages.t("downloads.connections.title"));
        label.setForeground(palette.text);
        label.setFont(font(Font.BOLD, 12));
        JLabel desc = new JLabel(Messages.t("downloads.connections.desc"));
        desc.setForeground(palette.muted);
        desc.setFont(font(Font.PLAIN, 10.5f));
        stepperText.add(label);
        stepperText.add(Box.createVerticalStrut(1));
        stepperText.add(desc);
        stepperRow.add(stepperText, BorderLayout.CENTER);
        JPanel stepper = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
        stepper.setOpaque(false);
        MiniButton minus = new MiniButton("\u2212", palette);
        MiniButton plus = new MiniButton("+", palette);
        gatedControls.add(minus);
        gatedControls.add(plus);
        connectionsValue.setForeground(palette.text);
        connectionsValue.setFont(font(Font.BOLD, 13));
        connectionsValue.setPreferredSize(new Dimension(20, 24));
        connectionsValue.setHorizontalAlignment(JLabel.CENTER);
        minus.addActionListener(e -> changeConnections(-1));
        plus.addActionListener(e -> changeConnections(1));
        stepper.add(minus);
        stepper.add(connectionsValue);
        stepper.add(plus);
        stepperRow.add(stepper, BorderLayout.EAST);
        fixRowHeight(stepperRow, 32);
        body.add(stepperRow);
        body.add(Box.createVerticalStrut(6));

        addToggleRow(body, Messages.t("downloads.browser.title"),
                Messages.t("downloads.browser.desc"),
                settings.browserVerification,
                enabled -> {
                    settings.browserVerification = enabled;
                    saveSilently();
                });
        return card;
    }

    private JPanel buildCacheCard() {
        RoundedPanel card = card(Messages.t("cache.title"), Messages.t("cache.subtitle"));
        JPanel body = cardBody(card);
        addToggleRow(body, Messages.t("cache.enabled.title"),
                Messages.t("cache.enabled.desc"),
                settings.cacheEnabled,
                enabled -> {
                    settings.cacheEnabled = enabled;
                    saveSilently();
                });
        body.add(Box.createVerticalStrut(6));
        JPanel stats = new JPanel(new BorderLayout());
        stats.setOpaque(false);
        cacheStats.setForeground(palette.muted);
        cacheStats.setFont(font(Font.PLAIN, 12));
        stats.add(cacheStats, BorderLayout.WEST);
        RoundButton clear = new RoundButton(Messages.t("cache.clear"), palette.row, palette.text, 10, palette);
        clear.setPreferredSize(new Dimension(104, 28));
        clear.addActionListener(e -> {
            CacheStore.clear();
            refreshDynamicLabels();
            statusLabel.setText(Messages.t("cache.cleared"));
            statusLabel.setForeground(palette.green);
        });
        gatedControls.add(clear);
        stats.add(clear, BorderLayout.EAST);
        fixRowHeight(stats, 28);
        body.add(stats);
        body.add(Box.createVerticalStrut(4));

        body.add(buildCacheStepperRow(Messages.t("cache.keep"), cacheAgeValue,
                () -> changeCacheAge(-1), () -> changeCacheAge(1)));
        body.add(Box.createVerticalStrut(3));
        body.add(buildCacheStepperRow(Messages.t("cache.max"), cacheSizeValue,
                () -> changeCacheSize(-256), () -> changeCacheSize(256)));
        return card;
    }

    private JPanel buildCacheStepperRow(String text, JLabel valueLabel,
                                        Runnable onMinus, Runnable onPlus) {
        JPanel row = new JPanel(new BorderLayout(8, 0));
        row.setOpaque(false);
        JLabel label = new JLabel(text);
        label.setForeground(palette.muted);
        label.setFont(font(Font.PLAIN, 11));
        row.add(label, BorderLayout.WEST);
        JPanel stepper = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        stepper.setOpaque(false);
        MiniButton minus = new MiniButton("\u2212", palette);
        MiniButton plus = new MiniButton("+", palette);
        gatedControls.add(minus);
        gatedControls.add(plus);
        valueLabel.setForeground(palette.text);
        valueLabel.setFont(font(Font.BOLD, 11));
        valueLabel.setPreferredSize(new Dimension(58, 22));
        valueLabel.setHorizontalAlignment(JLabel.RIGHT);
        minus.addActionListener(e -> onMinus.run());
        plus.addActionListener(e -> onPlus.run());
        stepper.add(minus);
        stepper.add(valueLabel);
        stepper.add(plus);
        row.add(stepper, BorderLayout.EAST);
        fixRowHeight(row, 26);
        return row;
    }

    private JComponent buildActionBar() {
        RoundedPanel bar = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 15, true);
        bar.setLayout(new BorderLayout(12, 0));
        bar.setBorder(BorderFactory.createEmptyBorder(6, 14, 6, 10));
        bar.setPreferredSize(new Dimension(100, 44));
        statusLabel.setForeground(palette.muted);
        statusLabel.setFont(font(Font.PLAIN, 11));
        if (!registered) {
            statusLabel.setText(Messages.t("status.unregistered"));
            statusLabel.setForeground(palette.warnTitle);
        } else {
            statusLabel.setText(Messages.t("status.local"));
        }
        bar.add(statusLabel, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.setOpaque(false);
        RoundButton save = new RoundButton(Messages.t("action.save"), palette.primaryStart,
                ThemePalette.contrastText(palette.primaryStart), 10, palette);
        save.setPreferredSize(new Dimension(buttonWidth(Messages.t("action.save"), 136, 30), 30));
        save.addActionListener(e -> {
            try {
                settings.save();
                statusLabel.setText(Messages.t("status.saved"));
                statusLabel.setForeground(palette.green);
            } catch (IOException error) {
                statusLabel.setText(Messages.t("status.saveFailed", error.getMessage()));
                statusLabel.setForeground(palette.red);
            }
        });
        buttons.add(save);

        RoundButton general = new RoundButton(Messages.t("action.general"), palette.row,
                palette.text, 10, palette);
        general.setPreferredSize(new Dimension(buttonWidth(Messages.t("action.general"), 130, 30), 30));
        general.setToolTipText(Messages.t("action.general.tooltip"));
        general.addActionListener(e -> showGeneralSettingsDialog());
        buttons.add(general);

        registerButton = new RoundButton(Messages.t("action.register"),
                registered ? palette.row : palette.green,
                registered ? palette.text : contrastText(palette.green), 10, palette);
        registerButton.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("action.register"), 132, 30), 30));
        registerButton.addActionListener(e -> {
            try {
                Registration.registerRunningJar();
                registered = true;
                saveSilently();
                rebuildUi(Messages.t("status.registered"));
            } catch (Exception error) {
                statusLabel.setText(HelperOutput.cleanMessage(error.getMessage()) == null
                        ? Messages.t("status.registerFailed") : error.getMessage());
                statusLabel.setForeground(palette.red);
            }
        });
        buttons.add(registerButton);

        RoundButton more = new RoundButton(Messages.t("action.extra"), palette.row,
                palette.text, 10, palette);
        more.setPreferredSize(new Dimension(buttonWidth(Messages.t("action.extra"), 120, 30), 30));
        more.setToolTipText(Messages.t("action.extra.tooltip"));
        more.addActionListener(e -> showMoreMenu(more));
        buttons.add(more);

        gatedControls.add(save);
        gatedControls.add(general);
        gatedControls.add(more);
        bar.add(buttons, BorderLayout.EAST);
        return bar;
    }

    private JComponent buildFooter() {
        JPanel footer = new JPanel(new BorderLayout());
        footer.setOpaque(false);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, palette.border),
                BorderFactory.createEmptyBorder(7, 24, 7, 24)));
        JLabel left = new JLabel(Messages.t("footer.protocol", Registration.ID));
        left.setForeground(palette.footer);
        left.setFont(font(Font.PLAIN, 11));
        JLabel right = new JLabel(Messages.t("footer.data", dataPathText()));
        right.setForeground(palette.footer);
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
        RoundedPanel card = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 16, true);
        card.setLayout(new BorderLayout());
        card.setBorder(BorderFactory.createEmptyBorder(12, 16, 10, 16));
        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(titleText);
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 15));
        heading.add(title);
        if (subtitleText != null) {
            JLabel subtitle = new JLabel(subtitleText);
            subtitle.setForeground(palette.muted);
            subtitle.setFont(font(Font.PLAIN, 11));
            heading.add(Box.createVerticalStrut(2));
            heading.add(subtitle);
        }
        card.add(heading, BorderLayout.NORTH);
        return card;
    }

    private JPanel cardBody(RoundedPanel card) {
        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBorder(BorderFactory.createEmptyBorder(9, 0, 0, 0));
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
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 12));
        JLabel desc = new JLabel(descText);
        desc.setForeground(palette.muted);
        desc.setFont(font(Font.PLAIN, 10.5f));
        text.add(title);
        text.add(Box.createVerticalStrut(1));
        text.add(desc);
        row.add(text, BorderLayout.CENTER);
        ToggleSwitch toggle = new ToggleSwitch(selected, palette);
        toggle.addActionListener(e -> {
            callback.changed(toggle.isSelected());
            toggle.repaint();
        });
        gatedControls.add(toggle);
        row.add(toggle, BorderLayout.EAST);
        fixRowHeight(row, 32);
        body.add(row);
    }

    private void changeConnections(int delta) {
        settings.maxConnections = HelperSettings.clampConnections(
                settings.maxConnections + delta);
        refreshDynamicLabels();
        saveSilently();
    }

    private void changeCacheAge(int delta) {
        settings.cacheMaxAgeDays = Math.max(1, Math.min(365,
                settings.cacheMaxAgeDays + delta));
        refreshDynamicLabels();
        saveSilently();
    }

    private void changeCacheSize(int delta) {
        settings.cacheMaxSizeMb = Math.max(64, Math.min(102400,
                settings.cacheMaxSizeMb + delta));
        refreshDynamicLabels();
        saveSilently();
    }

    private void applyGating() {
        for (JComponent control : gatedControls) {
            control.setEnabled(registered);
            control.repaint();
        }
        if (registerButton != null) {
            registerButton.setEnabled(true);
        }
    }

    private void refreshDynamicLabels() {
        connectionsValue.setText(String.valueOf(settings.maxConnections));
        cacheAgeValue.setText(settings.cacheMaxAgeDays == 1
                ? Messages.t("cache.day")
                : Messages.t("cache.days", settings.cacheMaxAgeDays));
        int mb = Math.max(64, Math.min(102400, settings.cacheMaxSizeMb));
        cacheSizeValue.setText(mb >= 1024 && mb % 1024 == 0
                ? (mb / 1024) + " GB" : mb + " MB");
        CacheStore.Stats stats = CacheStore.stats();
        String size = formatBytes(stats.bytes);
        cacheStats.setText(stats.files == 1
                ? Messages.t("cache.stats.one", stats.files, size)
                : Messages.t("cache.stats.many", stats.files, size));
    }

    private void saveSilently() {
        try {
            settings.save();
            if (statusLabel != null) {
                statusLabel.setText(Messages.t("status.saved"));
                statusLabel.setForeground(palette.green);
            }
        } catch (IOException error) {
            if (statusLabel != null) {
                statusLabel.setText(Messages.t("status.saveSettingsFailed"));
                statusLabel.setForeground(palette.red);
            }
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

    private static int buttonWidth(String text, int minimum, int padding) {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        int width = graphics.getFontMetrics(font(Font.BOLD, 12)).stringWidth(
                text == null ? "" : text) + padding;
        graphics.dispose();
        return Math.max(minimum, width);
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

    private static Color contrastText(Color background) {
        return ThemePalette.contrastText(background);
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

    private static final class ThemedSeparator extends JComponent {
        private final ThemePalette palette;

        ThemedSeparator(ThemePalette palette) {
            this.palette = palette;
            setPreferredSize(new Dimension(1, 9));
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 9));
        }

        @Override
        protected void paintComponent(Graphics g) {
            g.setColor(palette.border);
            int y = getHeight() / 2;
            g.drawLine(8, y, getWidth() - 8, y);
        }
    }

    private static final class ThemedMenuItem extends JMenuItem {
        private final ThemePalette palette;

        ThemedMenuItem(String text, ThemePalette palette) {
            super(text);
            this.palette = palette;
            setForeground(palette.text);
            setFont(font(Font.PLAIN, 12));
            setRolloverEnabled(true);
            setOpaque(false);
            setBorderPainted(false);
            setFocusPainted(false);
            setBorder(BorderFactory.createEmptyBorder(7, 12, 7, 12));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            if (isArmed() || getModel().isRollover()) {
                g2.setColor(palette.secondary);
                g2.fillRoundRect(2, 1, getWidth() - 4, getHeight() - 2, 8, 8);
            }
            g2.setColor(palette.text);
            g2.setFont(getFont());
            int baseline = (getHeight() - g2.getFontMetrics().getHeight()) / 2
                    + g2.getFontMetrics().getAscent();
            g2.drawString(getText(), 12, baseline);
            g2.dispose();
        }
    }

    private static final class AppearanceDialog {
        private final JDialog dialog;
        private final HelperSettings settings;
        private final Runnable onThemeChanged;

        AppearanceDialog(JFrame owner, HelperSettings settings, Runnable onThemeChanged) {
            this.settings = settings;
            this.onThemeChanged = onThemeChanged;
            this.dialog = new JDialog(owner, Messages.t("appearance.title"), true);
            dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
            dialog.setResizable(false);
        }

        void show() {
            rebuild(null);
            dialog.pack();
            dialog.setLocationRelativeTo(dialog.getOwner());
            dialog.setVisible(true);
        }

        private void rebuild(String status) {
            ThemePalette palette = ThemePalette.from(settings);
            JPanel root = new JPanel(new BorderLayout());
            root.setBackground(palette.bgTop);
            root.setBorder(BorderFactory.createEmptyBorder(16, 18, 14, 18));

            RoundedPanel card = new RoundedPanel(palette.cardTop, palette.cardBottom,
                    palette.border, 16, true);
            card.setLayout(new BorderLayout());
            card.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));

            JPanel heading = new JPanel(new BorderLayout());
            heading.setOpaque(false);
            JLabel title = new JLabel(Messages.t("appearance.title"));
            title.setForeground(palette.text);
            title.setFont(font(Font.BOLD, 17));
            JLabel summary = new JLabel(Messages.t("appearance.summary",
                    ThemePalette.modeLabel(settings.themeMode),
                    ThemePalette.accentLabel(palette.accent)));
            summary.setForeground(palette.accentText);
            summary.setFont(font(Font.BOLD, 12));
            heading.add(title, BorderLayout.WEST);
            heading.add(summary, BorderLayout.EAST);
            card.add(heading, BorderLayout.NORTH);

            JPanel body = new JPanel();
            body.setOpaque(false);
            body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
            body.setBorder(BorderFactory.createEmptyBorder(12, 0, 0, 0));

            JPanel modes = new JPanel(new GridLayout(1, 4, 4, 0));
            modes.setOpaque(false);
            for (String mode : ThemePalette.MODES) {
                OptionChip chip = new OptionChip(ThemePalette.modeLabel(mode),
                        ThemePalette.normalizeMode(settings.themeMode).equals(mode), palette);
                chip.addActionListener(e -> apply(() -> settings.themeMode = mode,
                        Messages.t("appearance.modeSet", ThemePalette.modeLabel(mode))));
                modes.add(chip);
            }
            modes.setPreferredSize(new Dimension(100, 28));
            modes.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
            body.add(modes);
            body.add(Box.createVerticalStrut(8));

            JPanel accents = new JPanel(new GridLayout(0, 5, 4, 4));
            accents.setOpaque(false);
            for (String accent : ThemePalette.ACCENTS) {
                AccentChip chip = new AccentChip(accent,
                        ThemePalette.accentChipLabel(accent),
                        ThemePalette.accentStartColor(accent, settings.themeSchemeHex),
                        ThemePalette.accentEndColor(accent, settings.themeSchemeHex),
                        palette.accent.equals(accent), palette);
                chip.setToolTipText(ThemePalette.accentLabel(accent));
                chip.addActionListener(e -> apply(() -> {
                    settings.themeAccent = accent;
                    if (ThemePalette.ACCENT_SCHEME.equals(accent)
                            && ThemePalette.normalizeHex(settings.themeSchemeHex).isEmpty()) {
                        settings.themeSchemeHex = "#6366F1";
                    }
                }, Messages.t("appearance.accentSet", ThemePalette.accentLabel(accent))));
                accents.add(chip);
            }
            accents.setPreferredSize(new Dimension(100, 82));
            accents.setMaximumSize(new Dimension(Integer.MAX_VALUE, 82));
            body.add(accents);
            body.add(Box.createVerticalStrut(8));

            JPanel schemeRow = new JPanel(new BorderLayout(8, 0));
            schemeRow.setOpaque(false);
            JLabel schemeLabel = new JLabel(Messages.t("appearance.customScheme"));
            schemeLabel.setForeground(palette.muted);
            schemeLabel.setFont(font(Font.PLAIN, 12));
            schemeRow.add(schemeLabel, BorderLayout.WEST);
            JTextField schemeField = new JTextField(
                    ThemePalette.normalizeHex(settings.themeSchemeHex).isEmpty()
                            ? "#6366F1" : ThemePalette.normalizeHex(settings.themeSchemeHex));
            schemeField.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
            schemeField.setForeground(palette.text);
            schemeField.setCaretColor(palette.text);
            schemeField.setBackground(palette.secondary);
            schemeField.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(palette.border),
                    BorderFactory.createEmptyBorder(3, 6, 3, 6)));
            schemeRow.add(schemeField, BorderLayout.CENTER);
            RoundButton apply = new RoundButton(Messages.t("common.apply"), palette.primaryStart,
                    ThemePalette.contrastText(palette.primaryStart), 8, palette);
            apply.setPreferredSize(new Dimension(76, 26));
            ActionListener applyScheme = e -> {
                String hex = ThemePalette.normalizeHex(schemeField.getText());
                if (hex.isEmpty()) {
                    rebuild(Messages.t("appearance.invalidScheme"));
                    return;
                }
                apply(() -> {
                    settings.themeAccent = ThemePalette.ACCENT_SCHEME;
                    settings.themeSchemeHex = hex;
                }, Messages.t("appearance.customApplied"));
            };
            apply.addActionListener(applyScheme);
            schemeField.addActionListener(applyScheme);
            schemeRow.add(apply, BorderLayout.EAST);
            schemeRow.setPreferredSize(new Dimension(100, 28));
            schemeRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
            body.add(schemeRow);
            body.add(Box.createVerticalStrut(8));

            JPanel tintRow = new JPanel(new BorderLayout(8, 0));
            tintRow.setOpaque(false);
            JLabel tintLabel = new JLabel(Messages.t("appearance.tint"));
            tintLabel.setForeground(palette.text);
            tintLabel.setFont(font(Font.PLAIN, 12));
            tintRow.add(tintLabel, BorderLayout.WEST);
            ToggleSwitch tint = new ToggleSwitch(settings.themeTintSurfaces, palette);
            tint.addActionListener(e -> apply(() ->
                    settings.themeTintSurfaces = tint.isSelected(),
                    Messages.t("appearance.tintUpdated")));
            tintRow.add(tint, BorderLayout.EAST);
            tintRow.setPreferredSize(new Dimension(100, 26));
            tintRow.setMaximumSize(new Dimension(Integer.MAX_VALUE, 26));
            body.add(tintRow);
            body.add(Box.createVerticalStrut(8));

            String invalidScheme = Messages.t("appearance.invalidScheme");
            JLabel statusLabel = new JLabel(status == null
                    ? Messages.t("appearance.changes") : status);
            statusLabel.setForeground(status != null && status.startsWith(invalidScheme)
                    ? palette.red : palette.muted);
            statusLabel.setFont(font(Font.PLAIN, 11));
            body.add(statusLabel);
            card.add(body, BorderLayout.CENTER);

            JPanel buttons = new JPanel(new BorderLayout());
            buttons.setOpaque(false);
            buttons.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
            RoundButton reset = new RoundButton(Messages.t("appearance.reset"), palette.row,
                    palette.text, 10, palette);
            reset.setPreferredSize(new Dimension(
                    buttonWidth(Messages.t("appearance.reset"), 172, 34), 32));
            reset.addActionListener(e -> apply(() -> {
                settings.themeMode = ThemePalette.MODE_SYSTEM;
                settings.themeAccent = ThemePalette.ACCENT_AURORA;
                settings.themeSchemeHex = "";
                settings.themeTintSurfaces = true;
            }, Messages.t("appearance.resetDone")));
            buttons.add(reset, BorderLayout.WEST);
            RoundButton done = new RoundButton(Messages.t("common.done"), palette.primaryStart,
                    ThemePalette.contrastText(palette.primaryStart), 10, palette);
            done.setPreferredSize(new Dimension(buttonWidth(Messages.t("common.done"), 92, 34), 32));
            done.addActionListener(e -> dialog.dispose());
            buttons.add(done, BorderLayout.EAST);
            card.add(buttons, BorderLayout.SOUTH);

            root.add(card, BorderLayout.CENTER);
            root.setPreferredSize(new Dimension(480, 350));
            dialog.setContentPane(root);
            if (dialog.isShowing()) {
                dialog.pack();
                dialog.revalidate();
                dialog.repaint();
            }
        }

        private void apply(Runnable change, String status) {
            change.run();
            try {
                settings.save();
            } catch (Exception error) {
                HelperFiles.log("Could not save appearance settings", error);
            }
            onThemeChanged.run();
            rebuild(status);
        }
    }

    private static final class RoundedPanel extends JPanel {
        private final Color fillTop;
        private final Color fillBottom;
        private final Color borderColor;
        private final int radius;
        private final boolean border;

        RoundedPanel(Color fillTop, Color fillBottom, Color borderColor,
                     int radius, boolean border) {
            this.fillTop = fillTop;
            this.fillBottom = fillBottom;
            this.borderColor = borderColor;
            this.radius = radius;
            this.border = border;
            setOpaque(false);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            if (fillTop.equals(fillBottom)) {
                g2.setColor(fillTop);
            } else {
                g2.setPaint(new GradientPaint(0, 0, fillTop,
                        0, Math.max(1, getHeight()), fillBottom));
            }
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            if (border) {
                g2.setColor(borderColor);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, radius, radius);
            }
            g2.dispose();
            super.paintComponent(g);
        }
    }

    private static final class RoundButton extends JButton {
        private final Color fill;
        private final Color foreground;
        private final int radius;
        private final ThemePalette palette;

        RoundButton(String text, Color fill, Color foreground, int radius,
                    ThemePalette palette) {
            super(text);
            this.fill = fill;
            this.foreground = foreground;
            this.radius = radius;
            this.palette = palette;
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
                paint = ThemePalette.mix(fill, palette.cardTop, 0.62);
            } else if (getModel().isPressed()) {
                paint = ThemePalette.mix(fill, Color.BLACK, 0.18);
            } else if (getModel().isRollover()) {
                paint = ThemePalette.mix(fill, Color.WHITE, 0.10);
            }
            g2.setColor(paint);
            int height = getHeight() - 1;
            g2.fillRoundRect(0, 0, getWidth() - 1, height, radius, radius);
            if (!isEnabled()) {
                g2.setColor(ThemePalette.mix(fill, palette.cardTop, 0.4));
                g2.drawRoundRect(0, 0, getWidth() - 1, height, radius, radius);
            }
            g2.dispose();
            setForeground(isEnabled() ? foreground : palette.disabledText);
            super.paintComponent(g);
        }
    }

    private static final class MiniButton extends JButton {
        private final ThemePalette palette;

        MiniButton(String text, ThemePalette palette) {
            super(text);
            this.palette = palette;
            setForeground(palette.text);
            setFont(font(Font.BOLD, 12));
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(24, 24));
            setMinimumSize(new Dimension(24, 24));
            setMaximumSize(new Dimension(24, 24));
            setMargin(new Insets(0, 0, 0, 0));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(isEnabled() ? palette.secondary
                    : ThemePalette.mix(palette.secondary, palette.cardTop, 0.55));
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
            g2.dispose();
            super.paintComponent(g);
        }

        @Override
        public void setEnabled(boolean enabled) {
            super.setEnabled(enabled);
            setForeground(enabled ? palette.text : palette.disabledText);
        }
    }

    private static final class ArrowButton extends JButton {
        private final boolean up;
        private final ThemePalette palette;

        ArrowButton(boolean up, ThemePalette palette) {
            super();
            this.up = up;
            this.palette = palette;
            setFocusable(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(24, 24));
            setMinimumSize(new Dimension(24, 24));
            setMaximumSize(new Dimension(24, 24));
            setMargin(new Insets(0, 0, 0, 0));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(isEnabled() ? palette.secondary
                    : ThemePalette.mix(palette.secondary, palette.cardTop, 0.55));
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 8, 8);
            g2.setColor(isEnabled() ? palette.text : palette.disabledText);
            int cx = getWidth() / 2;
            int cy = getHeight() / 2;
            int[] xs = {cx, cx - 4, cx + 4};
            int[] ys;
            if (up) {
                ys = new int[]{cy - 4, cy + 3, cy + 3};
            } else {
                ys = new int[]{cy + 4, cy - 3, cy - 3};
            }
            g2.fillPolygon(xs, ys, 3);
            g2.dispose();
        }
    }

    private static final class ToggleSwitch extends JToggleButton {
        private final ThemePalette palette;

        ToggleSwitch(boolean selected, ThemePalette palette) {
            super();
            this.palette = palette;
            setSelected(selected);
            setFocusable(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(42, 22));
            setMinimumSize(new Dimension(42, 22));
            setMaximumSize(new Dimension(42, 22));
            addItemListener(e -> repaint());
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            boolean on = isSelected();
            Color track = on
                    ? (isEnabled() ? palette.primaryStart
                    : ThemePalette.mix(palette.primaryStart, palette.cardTop, 0.55))
                    : ThemePalette.mix(palette.secondary, palette.cardTop, 0.1);
            if (!isEnabled()) {
                track = ThemePalette.mix(track, palette.cardTop, 0.48);
            }
            g2.setColor(track);
            g2.fillRoundRect(0, 1, 42, 19, 19, 19);
            int knobX = on ? 42 - 18 : 3;
            g2.setColor(isEnabled() ? (on
                    ? ThemePalette.contrastText(palette.primaryStart)
                    : ThemePalette.mix(palette.muted, palette.cardTop, 0.2))
                    : ThemePalette.mix(palette.muted, palette.cardTop, 0.55));
            g2.fillOval(knobX, 4, 14, 14);
            g2.dispose();
        }
    }

    private static final class CheckSquare extends JToggleButton {
        private final ThemePalette palette;

        CheckSquare(boolean selected, ThemePalette palette) {
            super();
            this.palette = palette;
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
                g2.setColor(isEnabled() ? palette.primaryStart
                        : ThemePalette.mix(palette.primaryStart, palette.cardTop, 0.55));
                g2.fillRoundRect(0, 2, 16, 16, 5, 5);
                g2.setColor(isEnabled()
                        ? ThemePalette.contrastText(palette.primaryStart)
                        : palette.disabledText);
                g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND,
                        BasicStroke.JOIN_ROUND));
                g2.drawLine(4, 10, 7, 13);
                g2.drawLine(7, 13, 12, 7);
            } else {
                g2.setColor(isEnabled() ? palette.secondaryBorder : palette.disabledText);
                g2.setStroke(new BasicStroke(1.4f));
                g2.drawRoundRect(0, 2, 15, 15, 5, 5);
            }
            g2.dispose();
        }
    }

    private static final class OptionChip extends JButton {
        private final boolean selected;
        private final ThemePalette palette;

        OptionChip(String text, boolean selected, ThemePalette palette) {
            super(text);
            this.selected = selected;
            this.palette = palette;
            setFont(font(Font.BOLD, 11));
            setFocusable(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setMargin(new Insets(0, 0, 0, 0));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            boolean on = selected;
            Color bg = on ? palette.primaryStart
                    : ThemePalette.mix(palette.secondary, palette.cardTop, 0.15);
            Color fg = on ? ThemePalette.contrastText(palette.primaryStart) : palette.text;
            if (!isEnabled()) {
                bg = ThemePalette.mix(bg, palette.cardTop, 0.55);
                fg = palette.disabledText;
            }
            g2.setColor(bg);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            if (!on && isEnabled()) {
                g2.setColor(palette.secondaryBorder);
                g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 12, 12);
            }
            g2.setColor(fg);
            g2.setFont(getFont());
            String label = getText();
            int width = g2.getFontMetrics().stringWidth(label);
            int baseline = (getHeight() - g2.getFontMetrics().getHeight()) / 2
                    + g2.getFontMetrics().getAscent();
            g2.drawString(label, (getWidth() - width) / 2, baseline);
            g2.dispose();
        }
    }

    private static final class AccentChip extends JButton {
        private final Color start;
        private final Color end;
        private final boolean selected;
        private final ThemePalette palette;

        AccentChip(String accent, String label, Color start, Color end,
                   boolean selected, ThemePalette palette) {
            super(label);
            this.start = start;
            this.end = end;
            this.selected = selected;
            this.palette = palette;
            setFont(font(Font.BOLD, 9.5f));
            setFocusable(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setMargin(new Insets(0, 0, 0, 0));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            Color bg = selected
                    ? ThemePalette.mix(palette.secondary, palette.primaryStart, 0.25)
                    : ThemePalette.mix(palette.secondary, palette.cardTop, 0.25);
            if (!isEnabled()) {
                bg = ThemePalette.mix(bg, palette.cardTop, 0.55);
            }
            g2.setColor(bg);
            g2.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 9, 9);
            g2.setColor(selected && isEnabled() ? palette.primaryStart
                    : palette.secondaryBorder);
            g2.setStroke(new BasicStroke(selected ? 1.5f : 1f));
            g2.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 1, 9, 9);
            int dot = 10;
            int dotX = 6;
            int dotY = (getHeight() - dot) / 2;
            g2.setPaint(new GradientPaint(dotX, dotY, start,
                    dotX + dot, dotY + dot, end));
            g2.fillOval(dotX, dotY, dot, dot);
            g2.setColor(isEnabled() ? palette.text : palette.disabledText);
            g2.setFont(getFont());
            g2.drawString(getText(), dotX + dot + 4, dotY + dot - 1);
            g2.dispose();
        }
    }

    private static final class Pill extends JComponent {
        private final ThemePalette palette;
        private String text;
        private Color fill;
        private Color foreground;
        private boolean dot;

        Pill(ThemePalette palette, String text, Color fill, Color foreground, boolean dot) {
            this.palette = palette;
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
