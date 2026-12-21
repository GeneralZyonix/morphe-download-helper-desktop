package be.alterra.morphehelper.desktop;

import javax.imageio.ImageIO;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.text.JTextComponent;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Cursor;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Image;
import java.awt.Insets;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionListener;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Modern tabbed desktop settings window for the helper. */
final class SettingsWindow {

    private static final int WINDOW_WIDTH = 1100;
    private static final int WINDOW_HEIGHT = 760;
    private static final int MIN_WIDTH = 940;
    private static final int MIN_HEIGHT = 660;

    private final HelperSettings settings;
    private final ThemePalette palette;
    private final boolean redactDataPath;
    private final JFrame frame;
    private final JPanel root;
    private final JPanel sourceList;
    private final JPanel cardHost;
    private final CardLayout cards;
    private final Map<String, NavTab> navTabs = new LinkedHashMap<>();
    private final JLabel cacheStats;
    private final JLabel cacheAgeValue;
    private final JLabel cacheSizeValue;
    private final JLabel statusLabel;
    private final JLabel connectionsValue;
    private final JLabel sourcesStatValue;
    private final JLabel cacheStatValue;
    private final List<JComponent> gatedControls = new ArrayList<>();
    private final List<PendingSave> pendingSaves = new ArrayList<>();
    private NavTab registerButton;
    private Image appIcon;
    private Image headerIcon;
    private Image developerAvatar;
    private boolean registered;
    private String selectedTab = "home";

    private SettingsWindow(HelperSettings settings, boolean redactDataPath) {
        this(settings, redactDataPath, null, null, "home");
    }

    private SettingsWindow(HelperSettings settings, boolean redactDataPath,
                           JFrame frame, String initialStatus, String initialTab) {
        this.settings = settings;
        Messages.configure(settings.uiLanguage);
        this.palette = ThemePalette.from(settings);
        this.redactDataPath = redactDataPath;
        this.frame = frame;
        this.selectedTab = validTab(initialTab) ? initialTab : "home";
        this.registered = Registration.registrationFile().isFile();
        this.appIcon = loadImage("/icon.png");
        this.headerIcon = loadImage("/header-icon.png");
        if (this.headerIcon == null) {
            this.headerIcon = this.appIcon;
        }
        this.developerAvatar = loadImage("/developer.png");
        this.cacheStats = new JLabel();
        this.cacheAgeValue = new JLabel();
        this.cacheSizeValue = new JLabel();
        this.statusLabel = new JLabel();
        this.connectionsValue = new JLabel();
        this.sourcesStatValue = new JLabel();
        this.cacheStatValue = new JLabel();
        this.sourceList = new JPanel();
        this.cards = new CardLayout();
        this.cardHost = new JPanel(cards);
        cardHost.setOpaque(false);

        root = new JPanel(new BorderLayout());
        root.setBackground(palette.bgTop);
        root.setPreferredSize(new Dimension(WINDOW_WIDTH, WINDOW_HEIGHT));

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(buildHeader(), BorderLayout.NORTH);
        top.add(buildNavBar(), BorderLayout.SOUTH);
        root.add(top, BorderLayout.NORTH);

        cardHost.add(buildHomePage(), "home");
        cardHost.add(buildSourcesPage(), "sources");
        cardHost.add(buildDownloadsPage(), "downloads");
        cardHost.add(buildSettingsPage(), "settings");
        root.add(cardHost, BorderLayout.CENTER);
        root.add(buildFooter(), BorderLayout.SOUTH);

        rebuildSources();
        applyGating();
        refreshDynamicLabels();
        selectTab(selectedTab);
        if (initialStatus != null) {
            setFooterStatus(initialStatus, palette.green);
        }
    }

    private static boolean validTab(String key) {
        return "home".equals(key) || "sources".equals(key)
                || "downloads".equals(key) || "settings".equals(key);
    }

    static void open(HelperSettings settings) {
        if (java.awt.GraphicsEnvironment.isHeadless()) {
            HelperFiles.log("No display available; use --register or --morphe-request");
            return;
        }
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame(Messages.t("app.title"));
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            SettingsWindow window = new SettingsWindow(settings, false, frame, null, "home");
            frame.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosing(java.awt.event.WindowEvent e) {
                    window.flushPendingSaves();
                }
            });
            frame.setContentPane(window.root);
            frame.setResizable(true);
            frame.pack();
            frame.setMinimumSize(new Dimension(MIN_WIDTH, MIN_HEIGHT));
            frame.setLocationRelativeTo(null);
            applyWindowIcons(frame, window.appIcon);
            frame.setVisible(true);
            window.applyGating();
        });
    }

    static void renderScreenshot(File target, HelperSettings settings) throws IOException {
        renderScreenshot(target, settings, WINDOW_WIDTH, WINDOW_HEIGHT);
    }

    static void renderScreenshot(File target, HelperSettings settings,
                                 int width, int height) throws IOException {
        SettingsWindow window = new SettingsWindow(settings, true, null, null,
                System.getProperty("morphe.helper.screenshotTab", "home"));
        window.root.setSize(width, height);
        layoutRecursively(window.root);
        layoutRecursively(window.root);
        BufferedImage image = new BufferedImage(width, height,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        configureGraphics(graphics);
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
        rebuildUi(status, selectedTab);
    }

    private void rebuildUi(String status, String tab) {
        if (frame == null) {
            return;
        }
        flushPendingSaves();
        SettingsWindow fresh = new SettingsWindow(settings, redactDataPath,
                frame, status, tab);
        frame.setContentPane(fresh.root);
        applyWindowIcons(frame, fresh.appIcon);
        frame.revalidate();
        frame.repaint();
    }

    private JComponent buildHeader() {
        JPanel header = new JPanel(new BorderLayout(18, 0)) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                configureGraphics(g2);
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
        header.setBorder(BorderFactory.createEmptyBorder(14, 24, 12, 24));

        JPanel left = new JPanel(new BorderLayout(14, 0));
        left.setOpaque(false);
        JComponent iconView = new JComponent() {
            @Override
            public Dimension getPreferredSize() {
                return new Dimension(64, 64);
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                configureGraphics(g2);
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                        RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setRenderingHint(RenderingHints.KEY_RENDERING,
                        RenderingHints.VALUE_RENDER_QUALITY);
                g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                int size = Math.min(getWidth(), getHeight());
                Image logo = headerIcon != null ? headerIcon : appIcon;
                if (logo != null) {
                    g2.drawImage(logo, 0, 0, size, size, null);
                } else {
                    g2.setColor(palette.primaryStart);
                    g2.fillRoundRect(0, 0, size, size, 24, 24);
                    g2.setColor(ThemePalette.contrastText(palette.primaryStart));
                    g2.setFont(font(Font.BOLD, 24));
                    g2.drawString("M", size / 3, size - size / 4);
                }
                g2.dispose();
            }
        };
        left.add(iconView, BorderLayout.WEST);

        JPanel titles = new JPanel();
        titles.setOpaque(false);
        titles.setLayout(new BoxLayout(titles, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(Messages.t("app.title"));
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 23));
        JLabel subtitle = new JLabel(Messages.t("app.subtitle"));
        subtitle.setForeground(palette.light
                ? ThemePalette.mix(palette.text, palette.muted, 0.25) : palette.muted);
        subtitle.setFont(font(Font.PLAIN, 12.5f));
        titles.add(title);
        titles.add(Box.createVerticalStrut(4));
        titles.add(subtitle);
        left.add(titles, BorderLayout.CENTER);
        header.add(left, BorderLayout.CENTER);

        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        right.setOpaque(false);
        Color registeredBg = ThemePalette.mix(palette.cardTop, palette.green, 0.20);
        if (registered) {
            right.add(new Pill(palette, Messages.t("header.registered"),
                    registeredBg, palette.green, true));
        } else {
            right.add(new Pill(palette, Messages.t("header.unregistered"),
                    palette.warnBg, palette.warnTitle, false));
        }
        right.add(new Pill(palette, "v" + BuildInfo.version(),
                palette.secondary, palette.accentText, false));
        header.add(right, BorderLayout.EAST);
        return header;
    }

    private JComponent buildNavBar() {
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setBackground(palette.bgTop);
        wrapper.setBorder(BorderFactory.createEmptyBorder(0, 20, 4, 20));
        JPanel tabs = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        tabs.setOpaque(false);
        tabs.setBorder(BorderFactory.createEmptyBorder(8, 0, 8, 0));
        addNavTab(tabs, "home", Messages.t("nav.home"));
        addNavTab(tabs, "sources", Messages.t("nav.sources"));
        addNavTab(tabs, "downloads", Messages.t("nav.downloads"));
        addNavTab(tabs, "settings", Messages.t("nav.settings"));
        wrapper.add(tabs, BorderLayout.CENTER);
        JPanel line = new JPanel();
        line.setBackground(palette.border);
        line.setPreferredSize(new Dimension(10, 1));
        wrapper.add(line, BorderLayout.SOUTH);
        return wrapper;
    }

    private void addNavTab(JPanel bar, String key, String text) {
        NavTab tab = new NavTab(text, palette);
        tab.addActionListener(e -> selectTab(key));
        navTabs.put(key, tab);
        bar.add(tab);
    }

    private void selectTab(String key) {
        if (!validTab(key)) {
            key = "home";
        }
        selectedTab = key;
        cards.show(cardHost, key);
        for (Map.Entry<String, NavTab> entry : navTabs.entrySet()) {
            entry.getValue().setActive(entry.getKey().equals(key));
        }
        cardHost.revalidate();
        cardHost.repaint();
        applyGating();
    }

    private JComponent buildHomePage() {
        JPanel page = new JPanel(new BorderLayout());
        page.setOpaque(false);
        JPanel content = new JPanel(new GridBagLayout());
        content.setOpaque(false);
        content.setBorder(BorderFactory.createEmptyBorder(4, 22, 12, 22));
        GridBagConstraints gc = new GridBagConstraints();
        gc.gridx = 0;
        gc.weightx = 1;
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.anchor = GridBagConstraints.NORTHWEST;
        gc.insets = new Insets(0, 0, 10, 0);

        RoundedPanel hero = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 18, true);
        hero.setLayout(new BorderLayout(16, 8));
        hero.setBorder(BorderFactory.createEmptyBorder(16, 20, 14, 20));
        JPanel heroText = new JPanel();
        heroText.setOpaque(false);
        heroText.setLayout(new BoxLayout(heroText, BoxLayout.Y_AXIS));
        JLabel heroTitle = new JLabel(Messages.t("home.hero.title"));
        heroTitle.setForeground(palette.text);
        heroTitle.setFont(font(Font.BOLD, 19));
        heroTitle.setAlignmentX(Component.LEFT_ALIGNMENT);
        WrapLabel heroDesc = new WrapLabel(Messages.t("home.hero.desc"),
                font(Font.PLAIN, 12), palette.muted);
        heroText.add(heroTitle);
        heroText.add(Box.createVerticalStrut(5));
        heroText.add(heroDesc);
        if (!registered) {
            heroText.add(Box.createVerticalStrut(12));
            JPanel heroActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
            heroActions.setOpaque(false);
            heroActions.setAlignmentX(Component.LEFT_ALIGNMENT);
            registerButton = new NavTab(Messages.t("action.register"),
                    palette.primaryStart,
                    ThemePalette.contrastText(palette.primaryStart), palette, true);
            registerButton.addActionListener(e -> {
                try {
                    Registration.registerRunningJar();
                    registered = true;
                    settings.save();
                    rebuildUi(Messages.t("status.registered"), selectedTab);
                } catch (Exception error) {
                    setFooterStatus(HelperOutput.cleanMessage(error.getMessage()) == null
                            ? Messages.t("status.registerFailed") : error.getMessage(),
                            palette.red);
                }
            });
            heroActions.add(registerButton);
            heroText.add(heroActions);
        }
        JPanel heroMeta = new JPanel(new BorderLayout(12, 0));
        heroMeta.setOpaque(false);
        heroMeta.setAlignmentX(Component.LEFT_ALIGNMENT);
        heroMeta.setBorder(BorderFactory.createEmptyBorder(8, 0, 0, 0));
        JLabel protocol = new JLabel(Messages.t("footer.protocol", Registration.ID));
        protocol.setForeground(palette.footer);
        protocol.setFont(font(Font.PLAIN, 11));
        heroMeta.add(protocol, BorderLayout.CENTER);
        JPanel developerCredit = new JPanel(new FlowLayout(FlowLayout.RIGHT, 4, 0));
        developerCredit.setOpaque(false);
        JLabel developedBy = new JLabel(Messages.t("about.developer"));
        developedBy.setForeground(palette.footer);
        developedBy.setFont(font(Font.PLAIN, 11));
        developerCredit.add(developedBy);
        LinkText developerName = new LinkText("GeneralZyonix", palette, 11f,
                () -> openUrl(DeveloperLinks.DEVELOPER_GITHUB));
        developerName.setToolTipText(Messages.t("about.openProfile"));
        developerCredit.add(developerName);
        heroMeta.add(developerCredit, BorderLayout.EAST);
        heroText.add(heroMeta);
        hero.add(heroText, BorderLayout.CENTER);
        gc.gridy = 0;
        content.add(hero, gc);

        JPanel stats = new JPanel(new GridLayout(1, 2, 12, 0));
        stats.setOpaque(false);
        RoundedPanel sourcesStat = statCard(Messages.t("home.stats.sources"),
                sourcesStatValue);
        RoundedPanel cacheStat = statCard(Messages.t("home.stats.cache"),
                cacheStatValue);
        stats.add(sourcesStat);
        stats.add(cacheStat);
        gc.gridy = 1;
        content.add(stats, gc);

        JLabel actionsTitle = new JLabel(Messages.t("home.actions.title"));
        actionsTitle.setForeground(palette.text);
        actionsTitle.setFont(font(Font.BOLD, 13.5f));
        actionsTitle.setBorder(BorderFactory.createEmptyBorder(2, 2, 0, 0));
        gc.gridy = 2;
        gc.insets = new Insets(0, 0, 6, 0);
        content.add(actionsTitle, gc);

        JPanel actions = new JPanel(new GridLayout(0, 2, 10, 10));
        actions.setOpaque(false);
        actions.add(actionTile("home.action.install.title", "home.action.install.desc",
                e -> showInstallerDialog()));
        actions.add(actionTile("home.action.updates.title", "home.action.updates.desc",
                e -> showUpdateDialog()));
        actions.add(actionTile("home.action.inspect.title", "home.action.inspect.desc",
                e -> showInspectApkDialog()));
        actions.add(actionTile("home.action.log.title", "home.action.log.desc",
                e -> showLogDialog()));
        actions.add(actionTile("home.action.status.title", "home.action.status.desc",
                e -> showSourceStatusDialog()));
        actions.add(actionTile("home.action.shortcut.title", "home.action.shortcut.desc",
                e -> showShortcutConfirmation()));
        actions.add(actionTile("home.action.folder.title", "home.action.folder.desc",
                e -> openDataFolder()));
        actions.add(actionTile("home.action.backup.title", "home.action.backup.desc",
                e -> backupSettings()));
        actions.add(actionTile("home.action.import.title", "home.action.import.desc",
                e -> importSettings()));
        actions.add(actionTile("home.action.reset.title", "home.action.reset.desc",
                e -> confirmResetSettings()));
        gc.gridy = 3;
        gc.insets = new Insets(0, 0, 0, 0);
        gc.weighty = 1;
        gc.anchor = GridBagConstraints.NORTH;
        content.add(actions, gc);

        page.add(scrollPane(content), BorderLayout.CENTER);
        return page;
    }

    private RoundedPanel statCard(String title, JLabel valueLabel) {
        RoundedPanel card = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 14, true);
        card.setLayout(new BorderLayout(6, 0));
        card.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        JLabel titleLabel = new JLabel(title);
        titleLabel.setForeground(palette.muted);
        titleLabel.setFont(font(Font.PLAIN, 11.5f));
        valueLabel.setForeground(palette.text);
        valueLabel.setFont(font(Font.BOLD, 13));
        card.add(titleLabel, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    private ActionTile actionTile(String titleKey, String descKey,
                                  ActionListener listener) {
        ActionTile tile = new ActionTile(Messages.t(titleKey),
                Messages.t(descKey), palette);
        tile.addActionListener(listener);
        gatedControls.add(tile);
        return tile;
    }

    private JComponent buildSourcesPage() {
        JPanel page = new JPanel(new BorderLayout());
        page.setOpaque(false);
        page.setBorder(BorderFactory.createEmptyBorder(8, 22, 14, 22));

        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(Messages.t("sources.title"));
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 19));
        JLabel hint = new JLabel(Messages.t("sources.hint"));
        hint.setForeground(palette.muted);
        hint.setFont(font(Font.PLAIN, 12));
        heading.add(title);
        heading.add(Box.createVerticalStrut(4));
        heading.add(hint);
        heading.setBorder(BorderFactory.createEmptyBorder(0, 2, 12, 2));
        page.add(heading, BorderLayout.NORTH);

        sourceList.setOpaque(false);
        sourceList.setLayout(new BoxLayout(sourceList, BoxLayout.Y_AXIS));
        JPanel listWrapper = new JPanel(new BorderLayout());
        listWrapper.setOpaque(false);
        listWrapper.add(sourceList, BorderLayout.NORTH);
        JScrollPane scroll = scrollPane(listWrapper);
        scroll.getVerticalScrollBar().setUnitIncrement(28);
        page.add(scroll, BorderLayout.CENTER);

        JLabel note = new JLabel(Messages.t("sources.note"));
        note.setForeground(palette.footer);
        note.setFont(font(Font.PLAIN, 11.5f));
        note.setBorder(BorderFactory.createEmptyBorder(10, 2, 0, 0));
        page.add(note, BorderLayout.SOUTH);
        return page;
    }

    private JComponent buildDownloadsPage() {
        JPanel page = new JPanel(new BorderLayout());
        page.setOpaque(false);
        JPanel content = new JPanel(new GridBagLayout());
        content.setOpaque(false);
        content.setBorder(BorderFactory.createEmptyBorder(8, 22, 22, 22));
        GridBagConstraints gc = new GridBagConstraints();
        gc.gridx = 0;
        gc.weightx = 1;
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.anchor = GridBagConstraints.NORTHWEST;
        gc.insets = new Insets(0, 0, 14, 0);

        RoundedPanel downloadsCard = card(Messages.t("downloads.title"),
                Messages.t("downloads.subtitle"));
        JPanel downloadsBody = cardBody(downloadsCard);
        addToggleRow(downloadsBody, Messages.t("downloads.multi.title"),
                Messages.t("downloads.multi.desc"),
                settings.multiConnectionDownloads,
                enabled -> {
                    settings.multiConnectionDownloads = enabled;
                    saveSilently();
                });
        downloadsBody.add(Box.createVerticalStrut(10));
        JPanel stepperRow = new JPanel(new BorderLayout(10, 0));
        stepperRow.setOpaque(false);
        JPanel stepperText = new JPanel();
        stepperText.setOpaque(false);
        stepperText.setLayout(new BoxLayout(stepperText, BoxLayout.Y_AXIS));
        JLabel label = new JLabel(Messages.t("downloads.connections.title"));
        label.setForeground(palette.text);
        label.setFont(font(Font.BOLD, 13));
        JLabel desc = new JLabel(Messages.t("downloads.connections.desc"));
        desc.setForeground(palette.muted);
        desc.setFont(font(Font.PLAIN, 11.5f));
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
        connectionsValue.setPreferredSize(new Dimension(24, 24));
        connectionsValue.setHorizontalAlignment(JLabel.CENTER);
        minus.addActionListener(e -> changeConnections(-1));
        plus.addActionListener(e -> changeConnections(1));
        stepper.add(minus);
        stepper.add(connectionsValue);
        stepper.add(plus);
        stepperRow.add(stepper, BorderLayout.EAST);
        fixRowHeight(stepperRow, 38);
        downloadsBody.add(stepperRow);
        downloadsBody.add(Box.createVerticalStrut(10));
        addToggleRow(downloadsBody, Messages.t("downloads.browser.title"),
                Messages.t("downloads.browser.desc"),
                settings.browserVerification,
                enabled -> {
                    settings.browserVerification = enabled;
                    saveSilently();
                });
        gc.gridy = 0;
        content.add(downloadsCard, gc);

        RoundedPanel cacheCard = card(Messages.t("cache.title"),
                Messages.t("cache.subtitle"));
        JPanel cacheBody = cardBody(cacheCard);
        addToggleRow(cacheBody, Messages.t("cache.enabled.title"),
                Messages.t("cache.enabled.desc"),
                settings.cacheEnabled,
                enabled -> {
                    settings.cacheEnabled = enabled;
                    saveSilently();
                });
        cacheBody.add(Box.createVerticalStrut(10));
        JPanel stats = new JPanel(new BorderLayout(10, 0));
        stats.setOpaque(false);
        cacheStats.setForeground(palette.muted);
        cacheStats.setFont(font(Font.PLAIN, 12));
        stats.add(cacheStats, BorderLayout.WEST);
        RoundButton clear = new RoundButton(Messages.t("cache.clear"),
                palette.row, palette.text, 10, palette);
        clear.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("cache.clear"), 112, 34), 30));
        clear.addActionListener(e -> {
            CacheStore.clear();
            refreshDynamicLabels();
            setFooterStatus(Messages.t("cache.cleared"), palette.green);
            saveSilently();
        });
        gatedControls.add(clear);
        stats.add(clear, BorderLayout.EAST);
        fixRowHeight(stats, 32);
        cacheBody.add(stats);
        cacheBody.add(Box.createVerticalStrut(10));
        cacheBody.add(buildCacheStepperRow(Messages.t("cache.keep"), cacheAgeValue,
                () -> changeCacheAge(-1), () -> changeCacheAge(1)));
        cacheBody.add(Box.createVerticalStrut(8));
        cacheBody.add(buildCacheStepperRow(Messages.t("cache.max"), cacheSizeValue,
                () -> changeCacheSize(-256), () -> changeCacheSize(256)));
        gc.gridy = 1;
        content.add(cacheCard, gc);
        gc.gridy = 2;
        gc.weighty = 1;
        gc.fill = GridBagConstraints.BOTH;
        content.add(Box.createGlue(), gc);

        page.add(scrollPane(content), BorderLayout.CENTER);
        return page;
    }

    private JComponent buildSettingsPage() {
        JPanel page = new JPanel(new BorderLayout());
        page.setOpaque(false);
        JPanel content = new JPanel(new GridBagLayout());
        content.setOpaque(false);
        content.setBorder(BorderFactory.createEmptyBorder(8, 22, 22, 22));
        GridBagConstraints gc = new GridBagConstraints();
        gc.gridx = 0;
        gc.weightx = 1;
        gc.fill = GridBagConstraints.HORIZONTAL;
        gc.anchor = GridBagConstraints.NORTHWEST;
        gc.insets = new Insets(0, 0, 14, 0);
        int row = 0;

        RoundedPanel appearance = card(Messages.t("appearance.title"),
                Messages.t("settings.appearance.subtitle"));
        JPanel appearanceBody = cardBody(appearance);
        JLabel summary = new JLabel(Messages.t("appearance.summary",
                ThemePalette.modeLabel(settings.themeMode),
                ThemePalette.accentLabel(palette.accent)));
        summary.setForeground(palette.accentText);
        summary.setFont(font(Font.BOLD, 12));
        appearanceBody.add(summary);
        appearanceBody.add(Box.createVerticalStrut(10));
        JPanel modes = new JPanel(new GridLayout(1, 4, 8, 0));
        modes.setOpaque(false);
        for (String mode : ThemePalette.MODES) {
            OptionChip chip = new OptionChip(ThemePalette.modeLabel(mode),
                    ThemePalette.normalizeMode(settings.themeMode).equals(mode), palette);
            gate(chip);
            chip.addActionListener(e -> applyAppearance(() -> settings.themeMode = mode,
                    Messages.t("appearance.modeSet", ThemePalette.modeLabel(mode))));
            modes.add(chip);
        }
        fixRowHeight(modes, 30);
        appearanceBody.add(modes);
        appearanceBody.add(Box.createVerticalStrut(10));
        JPanel accents = new JPanel(new GridLayout(0, 5, 6, 6));
        accents.setOpaque(false);
        for (String accent : ThemePalette.ACCENTS) {
            AccentChip chip = new AccentChip(accent,
                    ThemePalette.accentChipLabel(accent),
                    ThemePalette.accentStartColor(accent, settings.themeSchemeHex),
                    ThemePalette.accentEndColor(accent, settings.themeSchemeHex),
                    palette.accent.equals(accent), palette);
            chip.setToolTipText(ThemePalette.accentLabel(accent));
            gate(chip);
            chip.addActionListener(e -> applyAppearance(() -> {
                settings.themeAccent = accent;
                if (ThemePalette.ACCENT_SCHEME.equals(accent)
                        && ThemePalette.normalizeHex(settings.themeSchemeHex).isEmpty()) {
                    settings.themeSchemeHex = "#6366F1";
                }
            }, Messages.t("appearance.accentSet", ThemePalette.accentLabel(accent))));
            accents.add(chip);
        }
        fixRowHeight(accents, 82);
        appearanceBody.add(accents);
        appearanceBody.add(Box.createVerticalStrut(10));
        JPanel schemeRow = new JPanel(new BorderLayout(8, 0));
        schemeRow.setOpaque(false);
        JLabel schemeLabel = new JLabel(Messages.t("appearance.customScheme"));
        schemeLabel.setForeground(palette.muted);
        schemeLabel.setFont(font(Font.PLAIN, 12));
        schemeRow.add(schemeLabel, BorderLayout.WEST);
        JTextField schemeField = new JTextField(
                ThemePalette.normalizeHex(settings.themeSchemeHex).isEmpty()
                        ? "#6366F1" : ThemePalette.normalizeHex(settings.themeSchemeHex));
        styleTextField(schemeField);
        schemeField.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        gate(schemeField);
        schemeRow.add(schemeField, BorderLayout.CENTER);
        RoundButton apply = new RoundButton(Messages.t("common.apply"),
                palette.primaryStart,
                ThemePalette.contrastText(palette.primaryStart), 8, palette);
        apply.setPreferredSize(new Dimension(buttonWidth(Messages.t("common.apply"), 80, 30), 28));
        gate(apply);
        ActionListener applyScheme = e -> {
            String hex = ThemePalette.normalizeHex(schemeField.getText());
            if (hex.isEmpty()) {
                setFooterStatus(Messages.t("appearance.invalidScheme"), palette.red);
                return;
            }
            applyAppearance(() -> {
                settings.themeAccent = ThemePalette.ACCENT_SCHEME;
                settings.themeSchemeHex = hex;
            }, Messages.t("appearance.customApplied"));
        };
        apply.addActionListener(applyScheme);
        schemeField.addActionListener(applyScheme);
        schemeRow.add(apply, BorderLayout.EAST);
        fixRowHeight(schemeRow, 30);
        appearanceBody.add(schemeRow);
        appearanceBody.add(Box.createVerticalStrut(10));
        ToggleSwitch tint = new ToggleSwitch(settings.themeTintSurfaces, palette);
        gate(tint);
        tint.addActionListener(e -> applyAppearance(() -> {
            settings.themeTintSurfaces = tint.isSelected();
        }, Messages.t("appearance.tintUpdated")));
        appearanceBody.add(toggleRow(Messages.t("appearance.tint"),
                Messages.t("appearance.changes"), tint));
        gc.gridy = row++;
        content.add(appearance, gc);

        RoundedPanel language = card(Messages.t("settings.language.title"),
                Messages.t("settings.language.desc"));
        JPanel languageBody = cardBody(language);
        JPanel languageGrid = new JPanel(new GridLayout(0, 3, 8, 8));
        languageGrid.setOpaque(false);
        for (String code : Messages.LANGUAGES) {
            OptionChip chip = new OptionChip(Messages.languageLabel(code),
                    HelperSettings.normalizeLanguage(settings.uiLanguage).equals(code),
                    palette);
            gate(chip);
            chip.addActionListener(e -> {
                if (code.equals(HelperSettings.normalizeLanguage(settings.uiLanguage))) {
                    return;
                }
                settings.uiLanguage = code;
                Messages.configure(code);
                try {
                    settings.save();
                } catch (Exception error) {
                    HelperFiles.log("Could not save language setting", error);
                }
                rebuildUi(Messages.t("status.languageChanged",
                        Messages.languageLabel(code)), "settings");
            });
            languageGrid.add(chip);
        }
        languageBody.add(languageGrid);
        gc.gridy = row++;
        content.add(language, gc);

        RoundedPanel vt = card(Messages.t("general.vtSection"), null);
        JPanel vtBody = cardBody(vt);
        WrapLabel vtExplain = wrapLabel(Messages.t("general.vtExplain"));
        vtBody.add(vtExplain);
        vtBody.add(Box.createVerticalStrut(10));
        ToggleSwitch vtEnable = new ToggleSwitch(settings.virusTotalEnabled, palette);
        gate(vtEnable);
        vtEnable.addActionListener(e -> {
            settings.virusTotalEnabled = vtEnable.isSelected();
            saveSilently();
        });
        vtBody.add(toggleRow(Messages.t("general.vtEnable"),
                Messages.t("general.vtEnableDesc"), vtEnable));
        vtBody.add(Box.createVerticalStrut(8));
        JPanel vtKeyRow = new JPanel(new BorderLayout(10, 0));
        vtKeyRow.setOpaque(false);
        JLabel vtKeyLabel = new JLabel(Messages.t("general.vtKey"));
        vtKeyLabel.setForeground(palette.muted);
        vtKeyLabel.setFont(font(Font.PLAIN, 12));
        vtKeyLabel.setPreferredSize(new Dimension(92, 28));
        vtKeyRow.add(vtKeyLabel, BorderLayout.WEST);
        JPasswordField vtKey = new JPasswordField(settings.virusTotalApiKey);
        styleTextField(vtKey);
        vtKey.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        vtKey.setToolTipText(Messages.t("general.vtStorage"));
        gate(vtKey);
        onTextChanged(vtKey, () -> {
            settings.virusTotalApiKey = new String(vtKey.getPassword()).trim();
            saveSilently();
        });
        vtKeyRow.add(vtKey, BorderLayout.CENTER);
        fixRowHeight(vtKeyRow, 30);
        vtBody.add(vtKeyRow);
        vtBody.add(Box.createVerticalStrut(10));
        ToggleSwitch vtUpload = new ToggleSwitch(settings.virusTotalUploadUnknown, palette);
        gate(vtUpload);
        vtUpload.addActionListener(e -> {
            settings.virusTotalUploadUnknown = vtUpload.isSelected();
            saveSilently();
        });
        vtBody.add(toggleRow(Messages.t("general.vtUpload"),
                Messages.t("general.vtUploadDesc"), vtUpload));
        vtBody.add(Box.createVerticalStrut(8));
        WrapLabel vtNote = new WrapLabel(Messages.t("general.vtNote") + "  \u00b7  "
                + Messages.t("general.vtStorage"), font(Font.PLAIN, 11), palette.footer);
        vtBody.add(vtNote);
        gc.gridy = row++;
        content.add(vt, gc);

        RoundedPanel manual = card(Messages.t("general.manual.title"),
                Messages.t("general.manual.desc"));
        JPanel manualBody = cardBody(manual);
        JTextArea manualArea = themedTextArea();
        manualArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        manualArea.setText(String.join("\n", settings.manualLinks));
        gate(manualArea);
        onTextChanged(manualArea, () -> {
            settings.manualLinks.clear();
            settings.manualLinks.addAll(HelperSettings.parseManualLinks(manualArea.getText()));
            saveSilently();
        });
        JScrollPane manualScroll = new JScrollPane(manualArea);
        manualScroll.setPreferredSize(new Dimension(500, 82));
        manualScroll.setBorder(BorderFactory.createLineBorder(palette.border));
        manualScroll.getViewport().setBackground(palette.secondary);
        manualBody.add(manualScroll);
        gc.gridy = row++;
        content.add(manual, gc);

        RoundedPanel github = card(Messages.t("general.github.title"), null);
        JPanel githubBody = cardBody(github);
        JPanel githubTokenRow = new JPanel(new BorderLayout(10, 0));
        githubTokenRow.setOpaque(false);
        JLabel tokenLabel = new JLabel(Messages.t("general.githubToken"));
        tokenLabel.setForeground(palette.muted);
        tokenLabel.setFont(font(Font.PLAIN, 12));
        tokenLabel.setPreferredSize(new Dimension(200, 28));
        githubTokenRow.add(tokenLabel, BorderLayout.WEST);
        JPasswordField githubToken = new JPasswordField(settings.githubToken);
        styleTextField(githubToken);
        githubToken.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        githubToken.setToolTipText(Messages.t("general.githubTokenDesc"));
        gate(githubToken);
        onTextChanged(githubToken, () -> {
            settings.githubToken = new String(githubToken.getPassword()).trim();
            saveSilently();
        });
        githubTokenRow.add(githubToken, BorderLayout.CENTER);
        fixRowHeight(githubTokenRow, 30);
        githubBody.add(githubTokenRow);
        WrapLabel tokenDesc = new WrapLabel(Messages.t("general.githubTokenDesc"),
                font(Font.PLAIN, 11), palette.footer);
        tokenDesc.setBorder(BorderFactory.createEmptyBorder(4, 0, 10, 0));
        githubBody.add(tokenDesc);
        JLabel pinnedLabel = new JLabel(Messages.t("general.githubPinned"));
        pinnedLabel.setForeground(palette.text);
        pinnedLabel.setFont(font(Font.BOLD, 12));
        githubBody.add(pinnedLabel);
        WrapLabel pinnedDesc = new WrapLabel(Messages.t("general.githubPinnedDesc"),
                font(Font.PLAIN, 11), palette.muted);
        pinnedDesc.setBorder(BorderFactory.createEmptyBorder(2, 0, 6, 0));
        githubBody.add(pinnedDesc);
        JTextArea pinnedArea = themedTextArea();
        pinnedArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        pinnedArea.setText(String.join("\n", settings.githubPinnedRepos));
        gate(pinnedArea);
        onTextChanged(pinnedArea, () -> {
            settings.githubPinnedRepos.clear();
            settings.githubPinnedRepos.addAll(
                    HelperSettings.parsePinnedRepos(pinnedArea.getText()));
            saveSilently();
        });
        JScrollPane pinnedScroll = new JScrollPane(pinnedArea);
        pinnedScroll.setPreferredSize(new Dimension(500, 82));
        pinnedScroll.setBorder(BorderFactory.createLineBorder(palette.border));
        pinnedScroll.getViewport().setBackground(palette.secondary);
        githubBody.add(pinnedScroll);
        gc.gridy = row++;
        content.add(github, gc);

        RoundedPanel install = card(Messages.t("settings.install.title"),
                Messages.t("settings.install.desc"));
        JPanel installBody = cardBody(install);
        WrapLabel installPath = new WrapLabel(
                AppInstaller.resolveInstallDir(settings).getAbsolutePath(),
                font(Font.PLAIN, 12), palette.accentText);
        installBody.add(installPath);
        installBody.add(Box.createVerticalStrut(8));
        JPanel installButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        installButtons.setOpaque(false);
        RoundButton changeFolder = new RoundButton(Messages.t("install.changeFolder"),
                palette.row, palette.text, 10, palette);
        changeFolder.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("install.changeFolder"), 140, 34), 30));
        gate(changeFolder);
        changeFolder.addActionListener(e -> {
            File selected = chooseInstallDir(frame);
            if (selected != null) {
                settings.installDir = selected.getAbsolutePath();
                installPath.setText(settings.installDir);
                saveSilently();
            }
        });
        RoundButton defaultFolder = new RoundButton(Messages.t("install.defaultFolder"),
                palette.row, palette.text, 10, palette);
        defaultFolder.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("install.defaultFolder"), 120, 34), 30));
        gate(defaultFolder);
        defaultFolder.addActionListener(e -> {
            settings.installDir = "";
            installPath.setText(AppInstaller.resolveInstallDir(settings).getAbsolutePath());
            saveSilently();
        });
        installButtons.add(changeFolder);
        installButtons.add(defaultFolder);
        installBody.add(installButtons);
        gc.gridy = row++;
        content.add(install, gc);

        RoundedPanel about = card(Messages.t("settings.about.title"),
                Messages.t("settings.about.desc"));
        JPanel aboutBody = cardBody(about);
        JPanel developerRow = new JPanel(new BorderLayout(12, 0));
        developerRow.setOpaque(false);
        AvatarButton avatar = new AvatarButton(developerAvatar, palette, 52,
                () -> openUrl(DeveloperLinks.DEVELOPER_GITHUB));
        avatar.setToolTipText(Messages.t("about.openProfile"));
        developerRow.add(avatar, BorderLayout.WEST);
        JPanel developerText = new JPanel();
        developerText.setOpaque(false);
        developerText.setLayout(new BoxLayout(developerText, BoxLayout.Y_AXIS));
        JPanel creditLine = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        creditLine.setOpaque(false);
        creditLine.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel developedBy = new JLabel(Messages.t("about.developer"));
        developedBy.setForeground(palette.muted);
        developedBy.setFont(font(Font.PLAIN, 13));
        creditLine.add(developedBy);
        LinkText developerName = new LinkText("GeneralZyonix", palette, 13f,
                () -> openUrl(DeveloperLinks.DEVELOPER_GITHUB));
        developerName.setToolTipText(Messages.t("about.openProfile"));
        creditLine.add(developerName);
        developerText.add(creditLine);
        JLabel developerRole = new JLabel(Messages.t("about.developerRole"));
        developerRole.setForeground(palette.muted);
        developerRole.setFont(font(Font.PLAIN, 11.5f));
        developerRole.setAlignmentX(Component.LEFT_ALIGNMENT);
        developerText.add(developerRole);
        developerRow.add(developerText, BorderLayout.CENTER);
        aboutBody.add(developerRow);
        aboutBody.add(Box.createVerticalStrut(12));
        JPanel aboutLinks = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        aboutLinks.setOpaque(false);
        aboutLinks.add(linkButton(Messages.t("settings.about.desktop"),
                DeveloperLinks.DESKTOP_GITHUB));
        aboutLinks.add(linkButton(Messages.t("settings.about.reddit"),
                DeveloperLinks.REDDIT));
        aboutLinks.add(linkButton(Messages.t("settings.about.android"),
                DeveloperLinks.ANDROID_GITHUB));
        aboutBody.add(aboutLinks);
        gc.gridy = row++;
        content.add(about, gc);

        gc.gridy = row;
        gc.weighty = 1;
        gc.fill = GridBagConstraints.BOTH;
        content.add(Box.createGlue(), gc);
        page.add(scrollPane(content), BorderLayout.CENTER);
        return page;
    }

    private void applyAppearance(Runnable change, String status) {
        change.run();
        try {
            settings.save();
        } catch (Exception error) {
            HelperFiles.log("Could not save appearance settings", error);
        }
        rebuildUi(status, "settings");
    }

    private JPanel toggleRow(String title, String desc, JComponent control) {
        JPanel row = new JPanel(new BorderLayout(12, 0));
        row.setOpaque(false);
        JPanel text = new JPanel();
        text.setOpaque(false);
        text.setLayout(new BoxLayout(text, BoxLayout.Y_AXIS));
        JLabel titleLabel = new JLabel(title);
        titleLabel.setForeground(palette.text);
        titleLabel.setFont(font(Font.BOLD, 13));
        JLabel descLabel = new JLabel(desc);
        descLabel.setForeground(palette.muted);
        descLabel.setFont(font(Font.PLAIN, 11.5f));
        text.add(titleLabel);
        text.add(Box.createVerticalStrut(1));
        text.add(descLabel);
        row.add(text, BorderLayout.CENTER);
        row.add(control, BorderLayout.EAST);
        fixRowHeight(row, 42);
        return row;
    }

    private void addToggleRow(JPanel body, String titleText, String descText,
                              boolean selected, ToggleCallback callback) {
        ToggleSwitch toggle = new ToggleSwitch(selected, palette);
        toggle.addActionListener(e -> {
            callback.changed(toggle.isSelected());
            toggle.repaint();
        });
        gatedControls.add(toggle);
        body.add(toggleRow(titleText, descText, toggle));
    }

    private JPanel buildCacheStepperRow(String text, JLabel valueLabel,
                                        Runnable onMinus, Runnable onPlus) {
        JPanel row = new JPanel(new BorderLayout(8, 0));
        row.setOpaque(false);
        JLabel label = new JLabel(text);
        label.setForeground(palette.muted);
        label.setFont(font(Font.PLAIN, 12));
        row.add(label, BorderLayout.WEST);
        JPanel stepper = new JPanel(new FlowLayout(FlowLayout.RIGHT, 5, 0));
        stepper.setOpaque(false);
        MiniButton minus = new MiniButton("\u2212", palette);
        MiniButton plus = new MiniButton("+", palette);
        gatedControls.add(minus);
        gatedControls.add(plus);
        valueLabel.setForeground(palette.text);
        valueLabel.setFont(font(Font.BOLD, 12));
        valueLabel.setPreferredSize(new Dimension(72, 24));
        valueLabel.setHorizontalAlignment(JLabel.RIGHT);
        minus.addActionListener(e -> onMinus.run());
        plus.addActionListener(e -> onPlus.run());
        stepper.add(minus);
        stepper.add(valueLabel);
        stepper.add(plus);
        row.add(stepper, BorderLayout.EAST);
        fixRowHeight(row, 32);
        return row;
    }

    private JComponent buildFooter() {
        JPanel footer = new JPanel(new BorderLayout(12, 0));
        footer.setOpaque(false);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, palette.border),
                BorderFactory.createEmptyBorder(8, 24, 8, 24)));
        statusLabel.setForeground(palette.muted);
        statusLabel.setFont(font(Font.PLAIN, 11.5f));
        if (!registered) {
            statusLabel.setText(Messages.t("status.unregistered"));
            statusLabel.setForeground(palette.warnTitle);
        } else {
            statusLabel.setText(Messages.t("status.autoSaved"));
        }
        footer.add(statusLabel, BorderLayout.CENTER);
        JLabel data = new JLabel(Messages.t("footer.data", dataPathText()));
        data.setForeground(palette.footer);
        data.setFont(font(Font.PLAIN, 11));
        footer.add(data, BorderLayout.EAST);
        return footer;
    }

    private void setFooterStatus(String message, Color color) {
        if (statusLabel != null) {
            statusLabel.setText(message);
            statusLabel.setForeground(color);
        }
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

    private JScrollPane scrollPane(JComponent content) {
        JScrollPane scroll = new JScrollPane(content);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.getViewport().setBackground(palette.bgTop);
        scroll.setBackground(palette.bgTop);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        scroll.getVerticalScrollBar().setUI(new ModernScrollBarUI(palette));
        scroll.getVerticalScrollBar().setPreferredSize(new Dimension(10, 10));
        scroll.getVerticalScrollBar().setOpaque(false);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        return scroll;
    }

    private RoundedPanel card(String titleText, String subtitleText) {
        RoundedPanel card = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 16, true);
        card.setLayout(new BorderLayout());
        card.setBorder(BorderFactory.createEmptyBorder(14, 18, 12, 18));
        JPanel heading = new JPanel();
        heading.setOpaque(false);
        heading.setLayout(new BoxLayout(heading, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(titleText);
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 15));
        heading.add(title);
        if (subtitleText != null && !subtitleText.isEmpty()) {
            JLabel subtitle = new JLabel(subtitleText);
            subtitle.setForeground(palette.muted);
            subtitle.setFont(font(Font.PLAIN, 11.5f));
            heading.add(Box.createVerticalStrut(2));
            heading.add(subtitle);
        }
        card.add(heading, BorderLayout.NORTH);
        return card;
    }

    private JPanel cardBody(RoundedPanel card) {
        StackPanel body = new StackPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        body.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        card.add(body, BorderLayout.CENTER);
        return body;
    }

    private void rebuildSources() {
        sourceList.removeAll();
        for (int i = 0; i < settings.sourceOrder.size(); i++) {
            String key = settings.sourceOrder.get(i);
            final int index = i;
            RoundedPanel row = new RoundedPanel(palette.row, palette.row,
                    palette.border, 12, false);
            row.setLayout(new BorderLayout(12, 0));
            row.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 10));
            row.setAlignmentX(Component.LEFT_ALIGNMENT);
            row.setPreferredSize(new Dimension(520, 56));
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 56));
            row.setMinimumSize(new Dimension(300, 56));

            CheckSquare check = new CheckSquare(settings.isSourceEnabled(key), palette);
            check.setEnabled(registered);
            check.addActionListener(e -> {
                settings.setSourceEnabled(key, check.isSelected());
                saveSilently();
                refreshDynamicLabels();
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
            desc.setFont(font(Font.PLAIN, 11.5f));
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
            arrows.add(Box.createHorizontalStrut(6));
            arrows.add(down);
            row.add(arrows, BorderLayout.EAST);

            sourceList.add(row);
            sourceList.add(Box.createVerticalStrut(8));
        }
        sourceList.revalidate();
        sourceList.repaint();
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
        String cacheText = stats.files == 1
                ? Messages.t("cache.stats.one", stats.files, size)
                : Messages.t("cache.stats.many", stats.files, size);
        cacheStats.setText(cacheText);
        cacheStatValue.setText(cacheText);
        sourcesStatValue.setText(Messages.t("home.stats.sourcesValue",
                settings.enabledSources().size(), settings.sourceOrder.size()));
    }

    private void saveSilently() {
        try {
            settings.save();
            setFooterStatus(Messages.t("status.autoSaved"), palette.green);
        } catch (IOException error) {
            setFooterStatus(Messages.t("status.saveSettingsFailed"), palette.red);
        }
    }

    private void onTextChanged(JTextComponent field, Runnable saver) {
        PendingSave pending = new PendingSave();
        pending.saver = saver;
        pending.timer = new Timer(350, e -> {
            pendingSaves.remove(pending);
            saver.run();
        });
        pending.timer.setRepeats(false);
        pendingSaves.add(pending);
        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                pending.timer.restart();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                pending.timer.restart();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                pending.timer.restart();
            }
        });
        field.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                pending.timer.stop();
                pendingSaves.remove(pending);
                saver.run();
            }
        });
    }

    private void flushPendingSaves() {
        for (PendingSave pending : new ArrayList<>(pendingSaves)) {
            pending.timer.stop();
            pendingSaves.remove(pending);
            pending.saver.run();
        }
    }

    private File chooseInstallDir(Component parent) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(Messages.t("install.folderTitle"));
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        File current = AppInstaller.resolveInstallDir(settings);
        if (current.isDirectory()) {
            chooser.setCurrentDirectory(current);
        } else if (current.getParentFile() != null
                && current.getParentFile().isDirectory()) {
            chooser.setCurrentDirectory(current.getParentFile());
        }
        if (chooser.showOpenDialog(parent) == JFileChooser.APPROVE_OPTION) {
            return chooser.getSelectedFile();
        }
        return null;
    }

    private void gate(JComponent component) {
        gatedControls.add(component);
    }

    private void applyGating() {
        for (JComponent control : gatedControls) {
            control.setEnabled(registered);
            control.repaint();
        }
        if (registerButton != null) {
            registerButton.setEnabled(true);
            registerButton.repaint();
        }
        if (sourceList != null) {
            for (Component row : sourceList.getComponents()) {
                if (row instanceof JComponent) {
                    enableChildren((Container) row, registered);
                }
            }
        }
    }

    private void enableChildren(Container container, boolean enabled) {
        for (Component child : container.getComponents()) {
            if (child instanceof CheckSquare || child instanceof ArrowButton) {
                // Arrow state depends on position; rebuildSources already set it.
                if (!enabled) {
                    child.setEnabled(false);
                }
            } else if (child instanceof Container) {
                enableChildren((Container) child, enabled);
            }
        }
    }

    private RoundButton linkButton(String label, String url) {
        String text = label + " \u203a";
        RoundButton button = new RoundButton(text, palette.row,
                palette.accentText, 10, palette);
        button.setPreferredSize(new Dimension(
                buttonWidth(text, 96, 36), 30));
        button.addActionListener(e -> openUrl(url));
        return button;
    }

    private void openUrl(String url) {
        try {
            if (Desktop.isDesktopSupported()
                    && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(new java.net.URI(url));
            } else {
                setFooterStatus(Messages.t("status.linkFailed"), palette.red);
            }
        } catch (Exception error) {
            HelperFiles.log("Could not open link " + url, error);
            setFooterStatus(Messages.t("status.linkFailed"), palette.red);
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

    private void showSourceStatusDialog() {
        JDialog dialog = new JDialog(frame, Messages.t("source.status.title"), true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);
        JPanel rootPanel = new JPanel(new BorderLayout());
        rootPanel.setBackground(palette.bgTop);
        rootPanel.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        RoundedPanel cardPanel = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 16, true);
        cardPanel.setLayout(new BorderLayout());
        cardPanel.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        JLabel title = new JLabel(Messages.t("source.status.title"));
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 16));
        title.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
        cardPanel.add(title, BorderLayout.NORTH);
        JTextArea area = themedTextArea();
        area.setEditable(false);
        JScrollPane scroll = new JScrollPane(area);
        scroll.setPreferredSize(new Dimension(620, 360));
        scroll.setBorder(BorderFactory.createLineBorder(palette.border));
        scroll.getViewport().setBackground(palette.cardTop);
        cardPanel.add(scroll, BorderLayout.CENTER);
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
        RoundButton close = new RoundButton(Messages.t("common.close"),
                palette.primaryStart,
                ThemePalette.contrastText(palette.primaryStart), 10, palette);
        close.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("common.close"), 92, 34), 30));
        close.addActionListener(e -> dialog.dispose());
        buttons.add(close, BorderLayout.EAST);
        cardPanel.add(buttons, BorderLayout.SOUTH);
        rootPanel.add(cardPanel, BorderLayout.CENTER);
        dialog.setContentPane(rootPanel);
        dialog.pack();
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    private void showInspectApkDialog() {
        JDialog dialog = new JDialog(frame, Messages.t("inspect.title"), true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);
        JPanel rootPanel = new JPanel(new BorderLayout());
        rootPanel.setBackground(palette.bgTop);
        rootPanel.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        RoundedPanel cardPanel = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 16, true);
        cardPanel.setLayout(new BorderLayout());
        cardPanel.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(Messages.t("inspect.title"));
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 16));
        WrapLabel explain = new WrapLabel(Messages.t("inspect.explain"),
                font(Font.PLAIN, 11.5f), palette.muted, 620);
        explain.setBorder(BorderFactory.createEmptyBorder(3, 0, 8, 0));
        header.add(title);
        header.add(explain);
        cardPanel.add(header, BorderLayout.NORTH);
        JTextArea area = themedTextArea();
        area.setEditable(false);
        area.setText(Messages.t("inspect.noFile"));
        JScrollPane scroll = new JScrollPane(area);
        scroll.setPreferredSize(new Dimension(660, 360));
        scroll.setBorder(BorderFactory.createLineBorder(palette.border));
        scroll.getViewport().setBackground(palette.cardTop);
        cardPanel.add(scroll, BorderLayout.CENTER);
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
        cardPanel.add(buttons, BorderLayout.SOUTH);
        rootPanel.add(cardPanel, BorderLayout.CENTER);
        dialog.setContentPane(rootPanel);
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
        JPanel rootPanel = new JPanel(new BorderLayout());
        rootPanel.setBackground(palette.bgTop);
        rootPanel.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        RoundedPanel cardPanel = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 16, true);
        cardPanel.setLayout(new BorderLayout());
        cardPanel.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.setBorder(BorderFactory.createEmptyBorder(0, 0, 10, 0));
        JLabel title = new JLabel(Messages.t("log.title"));
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 16));
        JLabel recordsLabel = new JLabel(Messages.t("log.recordsTitle"));
        recordsLabel.setForeground(palette.accentText);
        recordsLabel.setFont(font(Font.BOLD, 11.5f));
        recordsLabel.setBorder(BorderFactory.createEmptyBorder(6, 0, 2, 0));
        WrapLabel recordsText = new WrapLabel(Messages.t("log.recordsText"),
                font(Font.PLAIN, 11.5f), palette.muted, 690);
        WrapLabel privacyLabel = new WrapLabel(Messages.t("log.privacyText"),
                font(Font.PLAIN, 11.5f), palette.green, 690);
        privacyLabel.setBorder(BorderFactory.createEmptyBorder(4, 0, 0, 0));
        header.add(title);
        header.add(recordsLabel);
        header.add(recordsText);
        header.add(privacyLabel);
        cardPanel.add(header, BorderLayout.NORTH);
        JTextArea area = themedTextArea();
        area.setEditable(false);
        JScrollPane scroll = new JScrollPane(area);
        scroll.setPreferredSize(new Dimension(740, 340));
        scroll.setBorder(BorderFactory.createLineBorder(palette.border));
        scroll.getViewport().setBackground(palette.cardTop);
        cardPanel.add(scroll, BorderLayout.CENTER);
        Runnable refresh = () -> {
            String text = HelperFiles.readLog();
            area.setText(text.isEmpty() ? Messages.t("log.empty") : text);
            area.setCaretPosition(area.getDocument().getLength());
            HelperFiles.log("Viewed helper log dialog");
        };
        Timer timer = new Timer(1500, e -> {
            String text = HelperFiles.readLog();
            area.setText(text.isEmpty() ? Messages.t("log.empty") : text);
            area.setCaretPosition(area.getDocument().getLength());
        });
        refresh.run();
        timer.start();
        JPanel buttons = new JPanel(new BorderLayout());
        buttons.setOpaque(false);
        buttons.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        JLabel savedLabel = new JLabel(" ");
        savedLabel.setForeground(palette.muted);
        savedLabel.setFont(font(Font.PLAIN, 11));
        JPanel actionButtons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actionButtons.setOpaque(false);
        RoundButton copy = new RoundButton(Messages.t("log.copy"),
                palette.row, palette.text, 10, palette);
        copy.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("log.copy"), 96, 34), 30));
        copy.setToolTipText(Messages.t("log.copy.tip"));
        copy.addActionListener(e -> {
            Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(area.getText()), null);
            savedLabel.setText(Messages.t("log.copied"));
            savedLabel.setForeground(palette.green);
        });
        RoundButton save = new RoundButton(Messages.t("log.save"),
                palette.row, palette.text, 10, palette);
        save.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("log.save"), 96, 34), 30));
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
        RoundButton clear = new RoundButton(Messages.t("log.clear"),
                palette.row, palette.text, 10, palette);
        clear.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("log.clear"), 96, 34), 30));
        clear.addActionListener(e -> {
            HelperFiles.clearLog();
            area.setText(Messages.t("log.empty"));
            HelperFiles.log("Helper log cleared from the app");
        });
        RoundButton close = new RoundButton(Messages.t("common.close"),
                palette.primaryStart,
                ThemePalette.contrastText(palette.primaryStart), 10, palette);
        close.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("common.close"), 92, 34), 30));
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
        cardPanel.add(buttons, BorderLayout.SOUTH);
        rootPanel.add(cardPanel, BorderLayout.CENTER);
        dialog.setContentPane(rootPanel);
        dialog.pack();
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    private void showInstallerDialog() {
        JDialog dialog = new JDialog(frame, Messages.t("install.title"), true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);
        JPanel rootPanel = new JPanel(new BorderLayout());
        rootPanel.setBackground(palette.bgTop);
        rootPanel.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        RoundedPanel cardPanel = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 16, true);
        cardPanel.setLayout(new BorderLayout());
        cardPanel.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(Messages.t("install.title"));
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 17));
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        WrapLabel explain = new WrapLabel(Messages.t("install.explain"),
                font(Font.PLAIN, 12), palette.muted, 500);
        explain.setAlignmentX(Component.LEFT_ALIGNMENT);
        WrapLabel updateHint = new WrapLabel(Messages.t("install.updateHint"),
                font(Font.PLAIN, 11.5f), palette.footer, 500);
        updateHint.setAlignmentX(Component.LEFT_ALIGNMENT);
        WrapLabel pathLabel = new WrapLabel("", font(Font.PLAIN, 12),
                palette.accentText, 500);
        pathLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
        Runnable updatePath = () -> pathLabel.setText(
                Messages.t("install.folder") + " "
                        + AppInstaller.resolveInstallDir(settings).getAbsolutePath());
        updatePath.run();
        body.add(title);
        body.add(Box.createVerticalStrut(8));
        body.add(explain);
        body.add(Box.createVerticalStrut(6));
        body.add(updateHint);
        body.add(Box.createVerticalStrut(8));
        body.add(pathLabel);
        body.add(Box.createVerticalStrut(8));
        JPanel folderButtons = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        folderButtons.setOpaque(false);
        folderButtons.setAlignmentX(Component.LEFT_ALIGNMENT);
        RoundButton choose = new RoundButton(Messages.t("install.changeFolder"),
                palette.row, palette.text, 10, palette);
        choose.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("install.changeFolder"), 140, 34), 30));
        choose.addActionListener(e -> {
            File selected = chooseInstallDir(dialog);
            if (selected != null) {
                settings.installDir = selected.getAbsolutePath();
                saveSilently();
                updatePath.run();
            }
        });
        RoundButton useDefault = new RoundButton(Messages.t("install.defaultFolder"),
                palette.row, palette.text, 10, palette);
        useDefault.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("install.defaultFolder"), 120, 34), 30));
        useDefault.addActionListener(e -> {
            settings.installDir = "";
            saveSilently();
            updatePath.run();
        });
        folderButtons.add(choose);
        folderButtons.add(useDefault);
        body.add(folderButtons);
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
        shortcutDesc.setFont(font(Font.PLAIN, 11));
        shortcutText.add(shortcutTitle);
        shortcutText.add(Box.createVerticalStrut(1));
        shortcutText.add(shortcutDesc);
        shortcutRow.add(shortcutText, BorderLayout.CENTER);
        shortcutToggle[0] = new ToggleSwitch(true, palette);
        shortcutRow.add(shortcutToggle[0], BorderLayout.EAST);
        fixRowHeight(shortcutRow, 42);
        body.add(shortcutRow);
        body.add(Box.createVerticalStrut(8));

        JLabel status = new JLabel(" ");
        status.setForeground(palette.muted);
        status.setFont(font(Font.PLAIN, 11.5f));
        status.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(status);
        cardPanel.add(body, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.setOpaque(false);
        buttons.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        RoundButton checkUpdates = new RoundButton(Messages.t("install.checkUpdates"),
                palette.row, palette.accentText, 10, palette);
        checkUpdates.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("install.checkUpdates"), 140, 34), 30));
        checkUpdates.addActionListener(e -> {
            dialog.dispose();
            showUpdateDialog();
        });
        buttons.add(checkUpdates);
        RoundButton install = new RoundButton(Messages.t("common.install"),
                palette.primaryStart,
                ThemePalette.contrastText(palette.primaryStart), 10, palette);
        install.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("common.install"), 104, 34), 30));
        install.addActionListener(e -> {
            install.setEnabled(false);
            status.setForeground(palette.muted);
            status.setText(Messages.t("install.installing"));
            try {
                File installed = AppInstaller.installRunningJar(settings,
                        shortcutToggle[0].isSelected());
                status.setForeground(palette.green);
                status.setText(Messages.t("install.installed",
                        installed.getParentFile().getAbsolutePath()));
                setFooterStatus(Messages.t("status.installed", BuildInfo.version()),
                        palette.green);
            } catch (Exception error) {
                status.setForeground(palette.red);
                String message = HelperOutput.cleanMessage(error.getMessage());
                status.setText(message == null ? Messages.t("install.failed") : message);
            } finally {
                install.setEnabled(true);
            }
        });
        buttons.add(install);
        RoundButton close = new RoundButton(Messages.t("common.close"),
                palette.row, palette.text, 10, palette);
        close.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("common.close"), 92, 34), 30));
        close.addActionListener(e -> dialog.dispose());
        buttons.add(close);
        cardPanel.add(buttons, BorderLayout.SOUTH);
        rootPanel.add(cardPanel, BorderLayout.CENTER);
        dialog.setContentPane(rootPanel);
        dialog.pack();
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    private void showUpdateDialog() {
        JDialog dialog = new JDialog(frame, Messages.t("update.title"), true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);
        JPanel rootPanel = new JPanel(new BorderLayout());
        rootPanel.setBackground(palette.bgTop);
        rootPanel.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        RoundedPanel cardPanel = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 16, true);
        cardPanel.setLayout(new BorderLayout());
        cardPanel.setBorder(BorderFactory.createEmptyBorder(14, 16, 12, 16));
        JPanel body = new JPanel();
        body.setOpaque(false);
        body.setLayout(new BoxLayout(body, BoxLayout.Y_AXIS));
        JLabel title = new JLabel(Messages.t("update.title"));
        title.setForeground(palette.text);
        title.setFont(font(Font.BOLD, 17));
        title.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel current = new JLabel(Messages.t("update.current", BuildInfo.version()));
        current.setForeground(palette.muted);
        current.setFont(font(Font.PLAIN, 11.5f));
        current.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel status = new JLabel(Messages.t("update.checking"));
        status.setForeground(palette.accentText);
        status.setFont(font(Font.PLAIN, 12.5f));
        status.setAlignmentX(Component.LEFT_ALIGNMENT);
        JLabel detail = new JLabel(" ");
        detail.setForeground(palette.muted);
        detail.setFont(font(Font.PLAIN, 11.5f));
        detail.setAlignmentX(Component.LEFT_ALIGNMENT);
        body.add(title);
        body.add(Box.createVerticalStrut(4));
        body.add(current);
        body.add(Box.createVerticalStrut(10));
        body.add(status);
        body.add(Box.createVerticalStrut(5));
        body.add(detail);
        cardPanel.add(body, BorderLayout.CENTER);

        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        buttons.setOpaque(false);
        buttons.setBorder(BorderFactory.createEmptyBorder(10, 0, 0, 0));
        final UpdateChecker.Release[] found = new UpdateChecker.Release[1];
        final boolean[] busy = {false};
        RoundButton install = new RoundButton(Messages.t("update.install"),
                palette.primaryStart,
                ThemePalette.contrastText(palette.primaryStart), 10, palette);
        install.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("update.install"), 142, 34), 30));
        install.setEnabled(false);
        RoundButton page = new RoundButton(Messages.t("update.openPage"),
                palette.row, palette.text, 10, palette);
        page.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("update.openPage"), 156, 34), 30));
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
                            true, false, settings);
                    HelperFiles.log("Update installed: v" + release.version
                            + " jar=" + installed.getAbsolutePath());
                    SwingUtilities.invokeLater(() -> {
                        status.setForeground(palette.green);
                        status.setText(Messages.t("update.installed", release.version));
                        detail.setText(Messages.t("update.installedCopy",
                                installed.getParentFile().getAbsolutePath()));
                        setFooterStatus(Messages.t("status.updateInstalled",
                                release.version), palette.green);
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
        RoundButton close = new RoundButton(Messages.t("common.close"),
                palette.row, palette.text, 10, palette);
        close.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("common.close"), 92, 34), 30));
        close.addActionListener(e -> dialog.dispose());
        buttons.add(close);
        cardPanel.add(buttons, BorderLayout.SOUTH);
        rootPanel.add(cardPanel, BorderLayout.CENTER);
        dialog.setContentPane(rootPanel);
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

    private void showShortcutConfirmation() {
        showConfirmDialog(Messages.t("shortcut.title"),
                Messages.t("shortcut.heading"), Messages.t("shortcut.body"),
                Messages.t("shortcut.confirm"), () -> {
                    try {
                        File file = DesktopShortcut.create();
                        setFooterStatus(Messages.t("status.desktopShortcutCreated",
                                file.getName()), palette.green);
                    } catch (Exception error) {
                        setFooterStatus(HelperOutput.cleanMessage(error.getMessage()) == null
                                ? Messages.t("status.shortcutFailed")
                                : error.getMessage(), palette.red);
                    }
                });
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
            setFooterStatus(Messages.t("status.backupDone", target.getName()),
                    palette.green);
        } catch (Exception error) {
            setFooterStatus(Messages.t("status.backupFailed", error.getMessage()),
                    palette.red);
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
            setFooterStatus(Messages.t("status.invalidSettings", error.getMessage()),
                    palette.red);
            return;
        }
        showConfirmDialog(Messages.t("import.confirmTitle"),
                Messages.t("import.confirmHeading"),
                Messages.t("import.confirmBody", source.getName()),
                Messages.t("import.confirmTitle"), () -> {
                    settings.replaceWith(imported);
                    saveSilently();
                    rebuildUi(Messages.t("status.settingsImported"), "settings");
                });
    }

    private void confirmResetSettings() {
        showConfirmDialog(Messages.t("reset.confirmTitle"),
                Messages.t("reset.confirmHeading"),
                Messages.t("reset.confirmBody"),
                Messages.t("reset.confirmTitle"), () -> {
                    settings.resetToDefaults();
                    saveSilently();
                    rebuildUi(Messages.t("status.settingsReset"), "settings");
                });
    }

    private void showConfirmDialog(String title, String heading, String body,
                                   String confirmText, Runnable onConfirm) {
        JDialog dialog = new JDialog(frame, title, true);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);
        JPanel rootPanel = new JPanel(new BorderLayout());
        rootPanel.setBackground(palette.bgTop);
        rootPanel.setBorder(BorderFactory.createEmptyBorder(18, 20, 16, 20));
        RoundedPanel cardPanel = new RoundedPanel(palette.cardTop, palette.cardBottom,
                palette.border, 16, true);
        cardPanel.setLayout(new BorderLayout());
        cardPanel.setBorder(BorderFactory.createEmptyBorder(16, 18, 14, 18));
        JLabel headingLabel = new JLabel(heading);
        headingLabel.setForeground(palette.text);
        headingLabel.setFont(font(Font.BOLD, 16));
        cardPanel.add(headingLabel, BorderLayout.NORTH);
        WrapLabel bodyLabel = new WrapLabel(body, font(Font.PLAIN, 12),
                palette.muted, 360);
        bodyLabel.setBorder(BorderFactory.createEmptyBorder(10, 0, 16, 0));
        cardPanel.add(bodyLabel, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        buttons.setOpaque(false);
        RoundButton cancel = new RoundButton(Messages.t("common.cancel"),
                palette.row, palette.text, 10, palette);
        cancel.setPreferredSize(new Dimension(
                buttonWidth(Messages.t("common.cancel"), 104, 34), 30));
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
        cardPanel.add(buttons, BorderLayout.SOUTH);
        rootPanel.add(cardPanel, BorderLayout.CENTER);
        dialog.setContentPane(rootPanel);
        dialog.pack();
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }

    private JTextArea themedTextArea() {
        JTextArea area = new JTextArea();
        area.setBackground(palette.secondary);
        area.setForeground(palette.text);
        area.setCaretColor(palette.text);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        area.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        return area;
    }

    private void styleTextField(JTextField field) {
        field.setForeground(palette.text);
        field.setCaretColor(palette.text);
        field.setBackground(palette.secondary);
        field.setFont(font(Font.PLAIN, 12));
        field.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(palette.secondaryBorder),
                BorderFactory.createEmptyBorder(4, 8, 4, 8)));
    }

    private WrapLabel wrapLabel(String text) {
        return new WrapLabel(text, font(Font.PLAIN, 12), palette.muted);
    }

    private static void applyWindowIcons(JFrame frame, Image source) {
        if (frame == null || source == null) {
            return;
        }
        List<Image> icons = new ArrayList<>();
        for (int size : new int[]{16, 20, 24, 32, 40, 48, 64, 128, 256}) {
            icons.add(scaledIcon(source, size));
        }
        frame.setIconImages(icons);
    }

    private static Image scaledIcon(Image source, int size) {
        BufferedImage image = new BufferedImage(size, size,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = image.createGraphics();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING,
                RenderingHints.VALUE_RENDER_QUALITY);
        g2.drawImage(source, 0, 0, size, size, null);
        g2.dispose();
        return image;
    }

    private static int buttonWidth(String text, int minimum, int padding) {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        int width = graphics.getFontMetrics(font(Font.BOLD, 12.5f)).stringWidth(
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

    private static void configureGraphics(Graphics2D g2) {
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
        g2.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,
                RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g2.setRenderingHint(RenderingHints.KEY_RENDERING,
                RenderingHints.VALUE_RENDER_QUALITY);
        g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL,
                RenderingHints.VALUE_STROKE_PURE);
        g2.setRenderingHint(RenderingHints.KEY_ALPHA_INTERPOLATION,
                RenderingHints.VALUE_ALPHA_INTERPOLATION_QUALITY);
    }

    private static Font font(int style, float size) {
        return new Font("Segoe UI", style, 12).deriveFont(style, size);
    }

    private static Image loadImage(String resourcePath) {
        try {
            URL url = SettingsWindow.class.getResource(resourcePath);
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

    private static void fixRowHeight(JComponent component, int height) {
        component.setPreferredSize(new Dimension(component.getPreferredSize().width, height));
        component.setMaximumSize(new Dimension(Integer.MAX_VALUE, height));
        component.setMinimumSize(new Dimension(100, height));
    }

    private interface ToggleCallback {
        void changed(boolean enabled);
    }

    private static final class NavTab extends JButton {
        private final ThemePalette palette;
        private final boolean primary;
        private boolean active;
        private final Color customFill;
        private final Color customText;

        NavTab(String text, ThemePalette palette) {
            this(text, null, null, palette, false);
        }

        NavTab(String text, Color fill, Color foreground, ThemePalette palette,
               boolean primary) {
            super(text);
            this.palette = palette;
            this.primary = primary;
            this.customFill = fill;
            this.customText = foreground;
            setFocusable(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setFont(font(Font.BOLD, 13));
            setMargin(new Insets(0, 0, 0, 0));
            setBorder(BorderFactory.createEmptyBorder(7, 18, 7, 18));
        }

        void setActive(boolean active) {
            this.active = active;
            repaint();
        }

        @Override
        public Dimension getPreferredSize() {
            int width = getFontMetrics(getFont()).stringWidth(getText()) + 36;
            if (primary) {
                width = Math.max(width, 150);
            }
            return new Dimension(width, 34);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
                configureGraphics(g2);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
            Color fill;
            Color foreground;
            if (primary) {
                fill = customFill != null ? customFill : palette.primaryStart;
                foreground = customText != null ? customText : palette.text;
                if (!isEnabled()) {
                    fill = ThemePalette.mix(fill, palette.cardTop, 0.55);
                    foreground = palette.disabledText;
                } else if (getModel().isPressed()) {
                    fill = ThemePalette.mix(fill, Color.BLACK, 0.16);
                } else if (getModel().isRollover()) {
                    fill = ThemePalette.mix(fill, Color.WHITE, 0.10);
                }
            } else if (active) {
                fill = palette.primaryStart;
                foreground = ThemePalette.contrastText(palette.primaryStart);
            } else {
                fill = getModel().isRollover()
                        ? ThemePalette.mix(palette.secondary, palette.cardTop, 0.15)
                        : palette.bgTop;
                foreground = palette.text;
            }
            g2.setColor(fill);
            float tabW = getWidth();
            float tabH = getHeight();
            float tabArc = Math.min(tabH, 34f);
            g2.fill(new RoundRectangle2D.Float(0f, 0f, tabW, tabH, tabArc, tabArc));
            if (!primary && !active) {
                g2.setColor(palette.border);
                g2.setStroke(new BasicStroke(1f));
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f,
                        Math.max(0f, tabW - 1f), Math.max(0f, tabH - 1f),
                        tabArc, tabArc));
            }
            g2.setColor(foreground);
            g2.setFont(getFont());
            int width = g2.getFontMetrics().stringWidth(getText());
            int baseline = (getHeight() - g2.getFontMetrics().getHeight()) / 2
                    + g2.getFontMetrics().getAscent();
            g2.drawString(getText(), (getWidth() - width) / 2, baseline);
            g2.dispose();
        }
    }

    private static final class LinkText extends JButton {
        private final ThemePalette palette;
        private boolean hover;

        LinkText(String text, ThemePalette palette, float size, Runnable action) {
            super(text);
            this.palette = palette;
            setFont(font(Font.BOLD, size));
            setForeground(palette.accentText);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setFocusPainted(false);
            setOpaque(false);
            setMargin(new Insets(0, 0, 0, 0));
            setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 0));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addActionListener(e -> action.run());
            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseEntered(java.awt.event.MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(java.awt.event.MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        @Override
        public Dimension getPreferredSize() {
            java.awt.FontMetrics metrics = getFontMetrics(getFont());
            return new Dimension(metrics.stringWidth(getText()) + 2,
                    metrics.getHeight() + 2);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            configureGraphics(g2);
            g2.setFont(getFont());
            g2.setColor(hover
                    ? ThemePalette.mix(palette.accentText, palette.text, 0.45)
                    : palette.accentText);
            java.awt.FontMetrics metrics = g2.getFontMetrics();
            g2.drawString(getText(), 1, metrics.getAscent());
            int underlineY = Math.min(getHeight() - 1, metrics.getAscent() + 2);
            g2.fillRect(1, underlineY, metrics.stringWidth(getText()), 1);
            g2.dispose();
        }
    }

    private static final class AvatarButton extends JComponent {
        private final Image image;
        private final ThemePalette palette;
        private final int size;
        private boolean hover;

        AvatarButton(Image image, ThemePalette palette, int size, Runnable action) {
            this.image = image;
            this.palette = palette;
            this.size = size;
            setPreferredSize(new Dimension(size, size));
            setMinimumSize(new Dimension(size, size));
            setMaximumSize(new Dimension(size, size));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseClicked(java.awt.event.MouseEvent e) {
                    action.run();
                }

                @Override
                public void mouseEntered(java.awt.event.MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(java.awt.event.MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
            configureGraphics(g2);
            java.awt.Shape clip = new java.awt.geom.Ellipse2D.Float(
                    0f, 0f, getWidth(), getHeight());
            g2.setClip(clip);
            if (image != null) {
                g2.drawImage(image, 0, 0, getWidth(), getHeight(), null);
            } else {
                g2.setColor(palette.primaryStart);
                g2.fill(clip);
            }
            g2.setClip(null);
            g2.setColor(hover ? palette.accentText : palette.border);
            g2.setStroke(new BasicStroke(hover ? 2f : 1.2f));
            g2.draw(new java.awt.geom.Ellipse2D.Float(0.6f, 0.6f,
                    Math.max(0f, getWidth() - 1.2f),
                    Math.max(0f, getHeight() - 1.2f)));
            g2.dispose();
        }
    }

    private static final class ActionTile extends JButton {
        private final String subtitle;
        private final ThemePalette palette;

        ActionTile(String title, String subtitle, ThemePalette palette) {
            super(title);
            this.subtitle = subtitle == null ? "" : subtitle;
            this.palette = palette;
            setFocusable(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setFont(font(Font.BOLD, 12.5f));
            setPreferredSize(new Dimension(320, 56));
            setMinimumSize(new Dimension(220, 56));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
                configureGraphics(g2);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
            Color bg = palette.row;
            if (isEnabled() && getModel().isRollover()) {
                bg = ThemePalette.mix(palette.row, palette.primaryStart, 0.14);
            } else if (isEnabled() && getModel().isPressed()) {
                bg = ThemePalette.mix(palette.row, palette.primaryStart, 0.22);
            }
            if (!isEnabled()) {
                bg = ThemePalette.mix(palette.row, palette.cardTop, 0.35);
            }
            g2.setColor(bg);
            g2.fill(new RoundRectangle2D.Float(0f, 0f, getWidth(), getHeight(),
                    14f, 14f));
            g2.setColor(isEnabled() ? palette.border : palette.secondaryBorder);
            g2.setStroke(new BasicStroke(1f));
            g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f,
                    Math.max(0f, getWidth() - 1f), Math.max(0f, getHeight() - 1f),
                    14f, 14f));
            int pad = 16;
            g2.setColor(isEnabled() ? palette.text : palette.disabledText);
            g2.setFont(getFont());
            g2.drawString(getText(), pad, 22);
            g2.setColor(isEnabled() ? palette.muted : palette.footer);
            g2.setFont(font(Font.PLAIN, 11.5f));
            String line = subtitle;
            int max = Math.max(40, getWidth() - pad * 2 - 18);
            if (g2.getFontMetrics().stringWidth(line) > max) {
                while (line.length() > 4
                        && g2.getFontMetrics().stringWidth(line + "\u2026") > max) {
                    line = line.substring(0, line.length() - 1);
                }
                line = line + "\u2026";
            }
            g2.drawString(line, pad, 40);
            g2.setColor(isEnabled() ? palette.accentText : palette.footer);
            g2.setFont(font(Font.BOLD, 15));
            g2.drawString("\u203a", getWidth() - 19, 32);
            g2.dispose();
        }
    }

    private static final class PendingSave {
        Timer timer;
        Runnable saver;
    }

    private static final class StackPanel extends JPanel {
        @Override
        public Component add(Component component) {
            if (component instanceof JComponent) {
                ((JComponent) component).setAlignmentX(Component.LEFT_ALIGNMENT);
            }
            return super.add(component);
        }
    }

    private static final class WrapLabel extends JComponent {
        private String text;
        private final int fixedWidth;
        private int wrappedForWidth = -1;
        private int wrappedHeight = 0;

        WrapLabel(String text, Font font, Color color) {
            this(text, font, color, 0);
        }

        WrapLabel(String text, Font font, Color color, int fixedWidth) {
            this.text = text == null ? "" : text;
            this.fixedWidth = Math.max(0, fixedWidth);
            setFont(font);
            setForeground(color);
            setOpaque(false);
            setAlignmentX(Component.LEFT_ALIGNMENT);
        }

        void setText(String value) {
            String next = value == null ? "" : value;
            if (!next.equals(text)) {
                text = next;
                wrappedForWidth = -1;
                revalidate();
                repaint();
            }
        }

        @Override
        public Dimension getPreferredSize() {
            int width = wrapWidth();
            return new Dimension(fixedWidth > 0 ? fixedWidth : 1, heightFor(width));
        }

        @Override
        public Dimension getMinimumSize() {
            Dimension preferred = getPreferredSize();
            return new Dimension(fixedWidth > 0 ? fixedWidth : 0, preferred.height);
        }

        @Override
        public Dimension getMaximumSize() {
            Dimension preferred = getPreferredSize();
            return new Dimension(fixedWidth > 0 ? fixedWidth : Integer.MAX_VALUE,
                    preferred.height);
        }

        @Override
        public void setBounds(int x, int y, int width, int height) {
            super.setBounds(x, y, width, height);
            if (fixedWidth <= 0 && width > 0) {
                int needed = heightFor(width);
                if (needed != height) {
                    revalidate();
                }
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
                configureGraphics(g2);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
            g2.setFont(getFont());
            g2.setColor(getForeground());
            FontMetrics metrics = g2.getFontMetrics();
            int width = wrapWidth();
            int baseline = metrics.getAscent();
            for (String line : wrap(width, metrics)) {
                g2.drawString(line, 0, baseline);
                baseline += metrics.getHeight();
            }
            g2.dispose();
        }

        private int wrapWidth() {
            if (fixedWidth > 0) {
                return fixedWidth;
            }
            return getWidth() > 0 ? getWidth() : 620;
        }

        private int heightFor(int width) {
            if (width == wrappedForWidth) {
                return wrappedHeight;
            }
            FontMetrics metrics = getFontMetrics(getFont());
            int height = wrap(width, metrics).size() * metrics.getHeight();
            wrappedForWidth = width;
            wrappedHeight = height;
            return height;
        }

        private java.util.List<String> wrap(int maxWidth, FontMetrics metrics) {
            java.util.List<String> lines = new ArrayList<>();
            if (maxWidth < 1) {
                maxWidth = 1;
            }
            if (text.isEmpty()) {
                lines.add("");
                return lines;
            }
            for (String paragraph : text.split("\n", -1)) {
                if (paragraph.isEmpty()) {
                    lines.add("");
                    continue;
                }
                StringBuilder line = new StringBuilder();
                for (String word : paragraph.split(" ")) {
                    if (word.isEmpty()) {
                        continue;
                    }
                    if (line.length() == 0) {
                        appendWord(lines, line, word, maxWidth, metrics);
                    } else if (metrics.stringWidth(line + " " + word) <= maxWidth) {
                        line.append(' ').append(word);
                    } else {
                        lines.add(line.toString());
                        line.setLength(0);
                        appendWord(lines, line, word, maxWidth, metrics);
                    }
                }
                if (line.length() > 0) {
                    lines.add(line.toString());
                }
            }
            return lines;
        }

        private void appendWord(java.util.List<String> lines, StringBuilder line,
                                String word, int maxWidth, FontMetrics metrics) {
            if (metrics.stringWidth(word) <= maxWidth) {
                line.append(word);
                return;
            }
            String remaining = word;
            while (!remaining.isEmpty()) {
                int cut = remaining.length();
                while (cut > 1 && metrics.stringWidth(remaining.substring(0, cut)) > maxWidth) {
                    cut--;
                }
                if (cut < remaining.length()) {
                    lines.add(remaining.substring(0, cut));
                    remaining = remaining.substring(cut);
                } else {
                    line.append(remaining);
                    remaining = "";
                }
            }
        }
    }

    private static final class ModernScrollBarUI extends javax.swing.plaf.basic.BasicScrollBarUI {
        private final ThemePalette palette;

        ModernScrollBarUI(ThemePalette palette) {
            this.palette = palette;
        }

        @Override
        protected void configureScrollBarColors() {
        }

        @Override
        protected JButton createDecreaseButton(int orientation) {
            return zeroButton();
        }

        @Override
        protected JButton createIncreaseButton(int orientation) {
            return zeroButton();
        }

        private JButton zeroButton() {
            JButton button = new JButton();
            button.setPreferredSize(new Dimension(0, 0));
            button.setMinimumSize(new Dimension(0, 0));
            button.setMaximumSize(new Dimension(0, 0));
            return button;
        }

        @Override
        protected void paintTrack(Graphics g, JComponent c, java.awt.Rectangle bounds) {
            Graphics2D g2 = (Graphics2D) g.create();
                configureGraphics(g2);
            g2.setColor(ThemePalette.mix(palette.bgTop, palette.secondary, 0.25));
            g2.fillRoundRect(bounds.x + 2, bounds.y, Math.max(1, bounds.width - 4),
                    bounds.height, 8, 8);
            g2.dispose();
        }

        @Override
        protected void paintThumb(Graphics g, JComponent c, java.awt.Rectangle bounds) {
            if (!c.isEnabled() || bounds.height <= 0) {
                return;
            }
            Graphics2D g2 = (Graphics2D) g.create();
                configureGraphics(g2);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(palette.secondaryBorder);
            g2.fillRoundRect(bounds.x + 2, bounds.y + 1,
                    Math.max(2, bounds.width - 4), Math.max(2, bounds.height - 2),
                    8, 8);
            g2.dispose();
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
                configureGraphics(g2);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            if (fillTop.equals(fillBottom)) {
                g2.setColor(fillTop);
            } else {
                g2.setPaint(new GradientPaint(0, 0, fillTop,
                        0, Math.max(1, getHeight()), fillBottom));
            }
            g2.fill(new RoundRectangle2D.Float(0f, 0f, getWidth(), getHeight(),
                    radius, radius));
            if (border) {
                g2.setColor(borderColor);
                g2.setStroke(new BasicStroke(1f));
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f,
                        Math.max(0f, getWidth() - 1f),
                        Math.max(0f, getHeight() - 1f), radius, radius));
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
            setFont(font(Font.BOLD, 12.5f));
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setMargin(new Insets(0, 10, 0, 10));
            setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
                configureGraphics(g2);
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
            float buttonW = getWidth();
            float buttonH = getHeight();
            g2.fill(new RoundRectangle2D.Float(0f, 0f, buttonW, buttonH,
                    radius, radius));
            if (!isEnabled()) {
                g2.setColor(ThemePalette.mix(fill, palette.cardTop, 0.4));
                g2.setStroke(new BasicStroke(1f));
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f,
                        Math.max(0f, buttonW - 1f), Math.max(0f, buttonH - 1f),
                        radius, radius));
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
            setFont(font(Font.BOLD, 13));
            setFocusPainted(false);
            setBorderPainted(false);
            setContentAreaFilled(false);
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            setPreferredSize(new Dimension(28, 28));
            setMinimumSize(new Dimension(28, 28));
            setMaximumSize(new Dimension(28, 28));
            setMargin(new Insets(0, 0, 0, 0));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
                configureGraphics(g2);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(isEnabled() ? palette.secondary
                    : ThemePalette.mix(palette.secondary, palette.cardTop, 0.55));
            g2.fill(new RoundRectangle2D.Float(0f, 0f, getWidth(), getHeight(),
                    9f, 9f));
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
            setPreferredSize(new Dimension(28, 28));
            setMinimumSize(new Dimension(28, 28));
            setMaximumSize(new Dimension(28, 28));
            setMargin(new Insets(0, 0, 0, 0));
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
                configureGraphics(g2);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(isEnabled() ? palette.secondary
                    : ThemePalette.mix(palette.secondary, palette.cardTop, 0.55));
            g2.fill(new RoundRectangle2D.Float(0f, 0f, getWidth(), getHeight(),
                    9f, 9f));
            g2.setColor(isEnabled() ? palette.text : palette.disabledText);
            int cx = getWidth() / 2;
            int cy = getHeight() / 2;
            int[] xs = {cx, cx - 5, cx + 5};
            int[] ys;
            if (up) {
                ys = new int[]{cy - 4, cy + 4, cy + 4};
            } else {
                ys = new int[]{cy + 4, cy - 4, cy - 4};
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
            setPreferredSize(new Dimension(46, 24));
            setMinimumSize(new Dimension(46, 24));
            setMaximumSize(new Dimension(46, 24));
            addItemListener(e -> repaint());
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
                configureGraphics(g2);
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
            g2.fill(new RoundRectangle2D.Float(0f, 1f, 46f, 22f, 22f, 22f));
            float knobX = on ? 46f - 20f : 4f;
            g2.setColor(isEnabled() ? (on
                    ? ThemePalette.contrastText(palette.primaryStart)
                    : ThemePalette.mix(palette.muted, palette.cardTop, 0.2))
                    : ThemePalette.mix(palette.muted, palette.cardTop, 0.55));
            g2.fill(new java.awt.geom.Ellipse2D.Float(knobX, 4f, 15f, 15f));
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
            setPreferredSize(new Dimension(22, 22));
            setMinimumSize(new Dimension(22, 22));
            setMaximumSize(new Dimension(22, 22));
            addItemListener(e -> repaint());
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
                configureGraphics(g2);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            boolean on = isSelected();
            if (on) {
                g2.setColor(isEnabled() ? palette.primaryStart
                        : ThemePalette.mix(palette.primaryStart, palette.cardTop, 0.55));
                g2.fill(new RoundRectangle2D.Float(0.5f, 2f, 18f, 18f, 5f, 5f));
                g2.setColor(isEnabled()
                        ? ThemePalette.contrastText(palette.primaryStart)
                        : palette.disabledText);
                g2.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND,
                        BasicStroke.JOIN_ROUND));
                g2.drawLine(4, 11, 8, 15);
                g2.drawLine(8, 15, 14, 7);
            } else {
                g2.setColor(isEnabled() ? palette.secondaryBorder : palette.disabledText);
                g2.setStroke(new BasicStroke(1.4f));
                g2.draw(new RoundRectangle2D.Float(0.5f, 1.5f, 18f, 18f, 5.5f, 5.5f));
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
            setFont(font(Font.BOLD, 12));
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
                configureGraphics(g2);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
            boolean on = selected;
            Color bg = on ? palette.primaryStart
                    : ThemePalette.mix(palette.secondary, palette.cardTop, 0.15);
            Color fg = on ? ThemePalette.contrastText(palette.primaryStart) : palette.text;
            if (!isEnabled()) {
                bg = ThemePalette.mix(bg, palette.cardTop, 0.55);
                fg = palette.disabledText;
            } else if (!on && getModel().isRollover()) {
                bg = ThemePalette.mix(bg, palette.primaryStart, 0.14);
            }
            g2.setColor(bg);
            float chipW = getWidth();
            float chipH = getHeight();
            g2.fill(new RoundRectangle2D.Float(0f, 0f, chipW, chipH, 12f, 12f));
            if (!on && isEnabled()) {
                g2.setColor(palette.secondaryBorder);
                g2.setStroke(new BasicStroke(1f));
                g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f,
                        Math.max(0f, chipW - 1f), Math.max(0f, chipH - 1f),
                        12f, 12f));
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
            setFont(font(Font.BOLD, 10.5f));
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
                configureGraphics(g2);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
            Color bg = selected
                    ? ThemePalette.mix(palette.secondary, palette.primaryStart, 0.25)
                    : ThemePalette.mix(palette.secondary, palette.cardTop, 0.25);
            if (!isEnabled()) {
                bg = ThemePalette.mix(bg, palette.cardTop, 0.55);
            } else if (!selected && getModel().isRollover()) {
                bg = ThemePalette.mix(bg, palette.primaryStart, 0.16);
            }
            g2.setColor(bg);
            float accentW = getWidth();
            float accentH = getHeight();
            g2.fill(new RoundRectangle2D.Float(0f, 0f, accentW, accentH, 9f, 9f));
            g2.setColor(selected && isEnabled() ? palette.primaryStart
                    : palette.secondaryBorder);
            g2.setStroke(new BasicStroke(selected ? 1.5f : 1f));
            g2.draw(new RoundRectangle2D.Float(0.5f, 0.5f,
                    Math.max(0f, accentW - 1f), Math.max(0f, accentH - 1f),
                    9f, 9f));
            int dot = 10;
            int dotX = 6;
            int dotY = (getHeight() - dot) / 2;
            g2.setPaint(new GradientPaint(dotX, dotY, start,
                    dotX + dot, dotY + dot, end));
            g2.fill(new java.awt.geom.Ellipse2D.Float(dotX, dotY, dot, dot));
            g2.setColor(isEnabled() ? palette.text : palette.disabledText);
            g2.setFont(getFont());
            g2.drawString(getText(), dotX + dot + 5, dotY + dot - 1);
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
            setFont(font(Font.BOLD, 11.5f));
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
            return new Dimension(textWidth + (dot ? 48 : 28), 30);
        }

        @Override
        protected void paintComponent(Graphics g) {
            Graphics2D g2 = (Graphics2D) g.create();
                configureGraphics(g2);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_LCD_HRGB);
            g2.setColor(fill);
            g2.fill(new RoundRectangle2D.Float(0f, 0f, getWidth(), getHeight(),
                    getHeight(), getHeight()));
            int x = 14;
            if (dot) {
                g2.setColor(foreground);
                g2.fill(new java.awt.geom.Ellipse2D.Float(12f, 11f, 7f, 7f));
                x = 26;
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
