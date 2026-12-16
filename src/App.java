import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.awt.GridLayout;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.awt.GraphicsEnvironment;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.WindowEvent;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.io.BufferedWriter;
import java.io.FileOutputStream;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.Base64;
import java.util.Vector;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import javax.swing.AbstractAction;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.KeyStroke;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JPopupMenu;
import javax.swing.JMenuItem;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import javax.swing.SwingConstants;
import javax.swing.event.TableModelEvent;
import javax.swing.Timer;

public class App {
    private static final String DATABASE_URL = "jdbc:sqlite:accounts.db";
    private static final String INSTANCE_LOCK_FILE = ".hello-app.lock";
    private static final int HISTORY_PAGE_SIZE = 200;
    private static final int HASH_ITERATIONS = 120000;
    private static final int SALT_LENGTH = 16;
    private static final int HASH_LENGTH = 32;
    private static boolean englishLanguage;
    private static String currentOperator = "系统";
    private static JLabel statusLeftLabel;
    private static JLabel statusRightLabel;
    private static JPanel historyPagerPanel;
    private static String statusOperation = "等待操作";
    private static String statusOperationEnglish = "Waiting";
    private static Timer statusTimer;
    private static FileChannel instanceChannel;
    private static FileLock instanceLock;

    private static String text(String chinese, String english) {
        return englishLanguage ? english : chinese;
    }

    private static void showAutoClosingMessageDialog(JFrame frame,
            String message, String title, int messageType) {
        JOptionPane messagePane = new JOptionPane(message, messageType);
        JDialog dialog = messagePane.createDialog(frame, title);
        dialog.setModal(false);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);

        Timer closeTimer = new Timer(500, event -> dialog.dispose());
        closeTimer.setRepeats(false);
        closeTimer.start();
        dialog.setVisible(true);
    }

    private static String masterTableName(String tableName) {
        if ("仓库表".equals(tableName)) {
            return text("仓库资料", "Warehouse Data");
        }
        if ("针表".equals(tableName)) {
            return text("针资料", "Needle Data");
        }
        if ("员工表".equals(tableName)) {
            return text("员工资料", "Employee Data");
        }
        return tableName;
    }

    private static String masterCodeLabel(String codeColumn) {
        if ("库号".equals(codeColumn)) {
            return text("库号", "Warehouse ID");
        }
        if ("针号".equals(codeColumn)) {
            return text("针号", "Needle ID");
        }
        if ("工号".equals(codeColumn)) {
            return text("工号", "Employee ID");
        }
        return codeColumn;
    }

    private static String masterNameLabel(String nameColumn) {
        if ("库名".equals(nameColumn)) {
            return text("库名", "Warehouse Name");
        }
        if ("针名".equals(nameColumn)) {
            return text("针名", "Needle Name");
        }
        if ("姓名".equals(nameColumn)) {
            return text("姓名", "Name");
        }
        return nameColumn;
    }

    private static void updateStatusAccount(String username) {
        if (statusLeftLabel == null) {
            return;
        }
        String role = isAdminAccount(username)
                ? text("管理员", "Administrator")
                : text("普通换针员", "Operator");
        statusLeftLabel.setText("WECHAT:yy136824586956  |  "
                + role + text("：", ": ") + username);
    }

    private static void updateStatusTimeAndOperation() {
        if (statusRightLabel == null) {
            return;
        }
        String time = LocalDateTime.now().format(
                DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        statusRightLabel.setText(time + "  |  "
                + (englishLanguage ? statusOperationEnglish : statusOperation));
    }

    private static void setStatusOperation(String operation,
                                           String operationEnglish) {
        statusOperation = operation;
        statusOperationEnglish = operationEnglish;
        updateStatusTimeAndOperation();
    }

    private static void setFixedMenuButtonSize(JButton button) {
        Dimension size = new Dimension(180, 58);
        button.setPreferredSize(size);
        button.setMinimumSize(size);
        button.setMaximumSize(size);
    }

    public static void main(String[] args) {
        if (args.length > 0 && "--simulate-needle-actions".equals(args[0])) {
            try {
                initializeDatabase();
                initializeBusinessTables();
                runNeedleActionSimulation();
                System.exit(0);
            } catch (SQLException | GeneralSecurityException exception) {
                exception.printStackTrace();
                System.exit(1);
            }
        }

        if (!acquireInstanceLock()) {
            JOptionPane.showMessageDialog(null,
                    "程序已经在运行，只允许启动一个实例。",
                    "无法启动", JOptionPane.WARNING_MESSAGE);
            System.exit(0);
        }

        SwingUtilities.invokeLater(() -> {
            try {
                initializeDatabase();
                initializeBusinessTables();
                showLoginDialog();
            } catch (SQLException | GeneralSecurityException exception) {
                exception.printStackTrace();
                JOptionPane.showMessageDialog(null,
                        "无法初始化账户数据库：" + exception.getMessage(),
                        "启动失败", JOptionPane.ERROR_MESSAGE);
                System.exit(1);
            }
        });
    }

    private static boolean acquireInstanceLock() {
        try {
            instanceChannel = new RandomAccessFile(new File(INSTANCE_LOCK_FILE), "rw").getChannel();
            instanceLock = instanceChannel.tryLock();
            if (instanceLock == null) {
                instanceChannel.close();
                instanceChannel = null;
                return false;
            }

            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    if (instanceLock != null) {
                        instanceLock.release();
                    }
                    if (instanceChannel != null) {
                        instanceChannel.close();
                    }
                } catch (java.io.IOException exception) {
                    exception.printStackTrace();
                }
            }));
            return true;
        } catch (java.io.IOException exception) {
            exception.printStackTrace();
            return false;
        }
    }

    private static void initializeDatabase() throws SQLException, GeneralSecurityException {
        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement createTable = connection.prepareStatement(
                     "CREATE TABLE IF NOT EXISTS accounts ("
                             + "username TEXT PRIMARY KEY, "
                             + "password_hash TEXT NOT NULL, "
                             + "salt TEXT NOT NULL, "
                             + "role TEXT NOT NULL DEFAULT 'operator')")) {
            createTable.execute();
        }
        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             Statement statement = connection.createStatement();
             ResultSet columns = statement.executeQuery("PRAGMA table_info(accounts)")) {
            boolean hasRole = false;
            while (columns.next()) {
                if ("role".equals(columns.getString("name"))) {
                    hasRole = true;
                    break;
                }
            }
            if (!hasRole) {
                try (Statement alterStatement = connection.createStatement()) {
                    alterStatement.execute(
                            "ALTER TABLE accounts ADD COLUMN role TEXT NOT NULL DEFAULT 'operator'");
                }
            }
            try (Statement updateStatement = connection.createStatement()) {
                updateStatement.execute(
                        "UPDATE accounts SET role = 'admin' WHERE username = 'test'");
                updateStatement.execute(
                        "UPDATE accounts SET role = 'operator' "
                                + "WHERE role IS NULL OR role = ''");
            }
        }

        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement findAccount = connection.prepareStatement(
                     "SELECT 1 FROM accounts WHERE username = ?")) {
            findAccount.setString(1, "test");
            try (ResultSet result = findAccount.executeQuery()) {
                if (!result.next()) {
                    char[] initialPassword = "test".toCharArray();
                    try {
                        byte[] salt = createSalt();
                        byte[] hash = hashPassword(initialPassword, salt);
                        try (PreparedStatement insertAccount = connection.prepareStatement(
                                "INSERT INTO accounts (username, password_hash, salt, role) "
                                        + "VALUES (?, ?, ?, ?)")) {
                            insertAccount.setString(1, "test");
                            insertAccount.setString(2, Base64.getEncoder().encodeToString(hash));
                            insertAccount.setString(3, Base64.getEncoder().encodeToString(salt));
                            insertAccount.setString(4, "admin");
                            insertAccount.executeUpdate();
                        }
                    } finally {
                        Arrays.fill(initialPassword, '\0');
                    }
                }
            }
        }
    }

    private static void initializeBusinessTables() throws SQLException {
        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             Statement statement = connection.createStatement()) {
            statement.execute(
                    "CREATE TABLE IF NOT EXISTS 仓库表 ("
                            + "库号 TEXT PRIMARY KEY, "
                            + "库名 TEXT)");
            statement.execute(
                    "CREATE TABLE IF NOT EXISTS 员工表 ("
                            + "工号 TEXT PRIMARY KEY, "
                            + "姓名 TEXT)");
            statement.execute(
                    "CREATE TABLE IF NOT EXISTS 针表 ("
                            + "针号 TEXT PRIMARY KEY, "
                            + "针名 TEXT)");
            statement.execute(
                    "CREATE TABLE IF NOT EXISTS 库存表 ("
                            + "针号 TEXT NOT NULL, "
                            + "库号 TEXT NOT NULL, "
                            + "数量 INTEGER NOT NULL DEFAULT 0, "
                            + "PRIMARY KEY (针号, 库号))");
            statement.execute(
                    "CREATE TABLE IF NOT EXISTS 操作记录表 ("
                            + "记录号 INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "操作 TEXT NOT NULL, "
                            + "针号 TEXT NOT NULL, "
                            + "源库号 TEXT, "
                            + "目标库号 TEXT, "
                            + "数量 INTEGER NOT NULL, "
                            + "操作时间 TEXT NOT NULL, "
                            + "操作员 TEXT NOT NULL, "
                            + "工号 TEXT)");
            try (ResultSet columns = statement.executeQuery("PRAGMA table_info(操作记录表)") ) {
                boolean hasEmployeeCode = false;
                while (columns.next()) {
                    if ("工号".equals(columns.getString("name"))) {
                        hasEmployeeCode = true;
                        break;
                    }
                }
                if (!hasEmployeeCode) {
                    statement.execute("ALTER TABLE 操作记录表 ADD COLUMN 工号 TEXT");
                }
            }
            statement.execute(
                    "CREATE TABLE IF NOT EXISTS 库存变动记录表 ("
                            + "记录号 INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "操作 TEXT NOT NULL, "
                            + "针号 TEXT NOT NULL, "
                            + "源库号 TEXT, "
                            + "目标库号 TEXT, "
                            + "数量 INTEGER NOT NULL, "
                            + "操作时间 TEXT NOT NULL, "
                            + "操作员 TEXT NOT NULL, "
                            + "变动前 INTEGER NOT NULL, "
                            + "变动后 INTEGER NOT NULL)");
            statement.execute(
                    "CREATE TABLE IF NOT EXISTS 结算表 ("
                            + "结算号 INTEGER PRIMARY KEY AUTOINCREMENT, "
                            + "针号 TEXT NOT NULL, "
                            + "好针出库 INTEGER NOT NULL, "
                            + "坏针入库 INTEGER NOT NULL, "
                            + "坏针出库 INTEGER NOT NULL, "
                            + "报废入库 INTEGER NOT NULL, "
                            + "是否结平 TEXT NOT NULL, "
                            + "结算时间 TEXT NOT NULL, "
                            + "操作员 TEXT NOT NULL)");
            statement.execute("INSERT OR IGNORE INTO 仓库表 (库号, 库名) VALUES ('G', '好针仓')");
            statement.execute("INSERT OR IGNORE INTO 仓库表 (库号, 库名) VALUES ('B', '坏针仓')");
            statement.execute("INSERT OR IGNORE INTO 仓库表 (库号, 库名) VALUES ('S', '报废仓')");
        }
    }

    private static byte[] createSalt() {
        byte[] salt = new byte[SALT_LENGTH];
        new SecureRandom().nextBytes(salt);
        return salt;
    }

    private static byte[] hashPassword(char[] password, byte[] salt)
            throws GeneralSecurityException {
        PBEKeySpec keySpec = new PBEKeySpec(password, salt, HASH_ITERATIONS, HASH_LENGTH * 8);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(keySpec)
                    .getEncoded();
        } finally {
            keySpec.clearPassword();
        }
    }

    private static boolean authenticate(String username, char[] password)
            throws SQLException, GeneralSecurityException {
        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT password_hash, salt FROM accounts WHERE username = ?")) {
            statement.setString(1, username);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return false;
                }
                byte[] expectedHash = Base64.getDecoder().decode(result.getString("password_hash"));
                byte[] salt = Base64.getDecoder().decode(result.getString("salt"));
                byte[] actualHash = hashPassword(password, salt);
                return MessageDigest.isEqual(expectedHash, actualHash);
            }
        }
    }

    private static boolean isAdminAccount(String username) {
        if ("test".equals(username)) {
            return true;
        }
        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT role FROM accounts WHERE username = ?")) {
            statement.setString(1, username);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() && "admin".equals(result.getString("role"));
            }
        } catch (SQLException exception) {
            exception.printStackTrace();
            return false;
        }
    }

    private static void showLoginDialog() {
        JDialog dialog = new JDialog((Window) null,
                englishLanguage ? "Login" : "登录",
                JDialog.ModalityType.APPLICATION_MODAL);
        dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
        dialog.setResizable(false);

        JTextField usernameField = new JTextField(16);
        JPasswordField passwordField = new JPasswordField(16);
        JButton loginButton = new JButton(text("登录 (Alt+L)", "Login (Alt+L)"));
        JButton cancelButton = new JButton(text("取消 (Alt+C)", "Cancel (Alt+C)"));
        loginButton.setMnemonic(KeyEvent.VK_L);
        cancelButton.setMnemonic(KeyEvent.VK_C);
        loginButton.setDisplayedMnemonicIndex(8);
        cancelButton.setDisplayedMnemonicIndex(8);

        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints constraints = new GridBagConstraints();
        constraints.insets = new Insets(8, 8, 8, 8);
        constraints.fill = GridBagConstraints.HORIZONTAL;

        constraints.gridx = 0;
        constraints.gridy = 0;
        panel.add(new JLabel(text("用户名：", "Username:"), SwingConstants.RIGHT), constraints);
        constraints.gridx = 1;
        panel.add(usernameField, constraints);

        constraints.gridx = 0;
        constraints.gridy = 1;
        panel.add(new JLabel(text("密码：", "Password:"), SwingConstants.RIGHT), constraints);
        constraints.gridx = 1;
        panel.add(passwordField, constraints);

        JPanel buttons = new JPanel();
        buttons.add(loginButton);
        buttons.add(cancelButton);
        constraints.gridx = 0;
        constraints.gridy = 2;
        constraints.gridwidth = 2;
        panel.add(buttons, constraints);

        loginButton.addActionListener(event -> {
            String username = usernameField.getText().trim();
            char[] password = passwordField.getPassword();

            try {
                if (username.isEmpty() || password.length == 0) {
                    JOptionPane.showMessageDialog(dialog,
                            text("请输入用户名和密码。", "Please enter username and password."),
                            text("登录失败", "Login Failed"),
                            JOptionPane.WARNING_MESSAGE);
                    usernameField.setText("");
                    usernameField.requestFocusInWindow();
                    return;
                }

                if (!authenticate(username, password)) {
                    JOptionPane.showMessageDialog(dialog,
                            text("用户名或密码错误。", "Invalid username or password."),
                            text("登录失败", "Login Failed"),
                            JOptionPane.WARNING_MESSAGE);
                    usernameField.setText("");
                    usernameField.requestFocusInWindow();
                    return;
                }

                dialog.dispose();
                showMainWindow(username);
            } catch (SQLException | GeneralSecurityException exception) {
                exception.printStackTrace();
                JOptionPane.showMessageDialog(dialog,
                        text("登录验证失败：" + exception.getMessage(),
                                "Login verification failed: " + exception.getMessage()),
                        text("登录失败", "Login Failed"),
                        JOptionPane.ERROR_MESSAGE);
                usernameField.setText("");
                usernameField.requestFocusInWindow();
            } finally {
                Arrays.fill(password, '\0');
                passwordField.setText("");
            }
        });

        cancelButton.addActionListener(event -> {
    		dialog.dispose();
   	 	    System.exit(0);
	    });
        usernameField.addActionListener(event -> passwordField.requestFocusInWindow());
        passwordField.addActionListener(event -> loginButton.requestFocusInWindow());

        dialog.setContentPane(panel);
        dialog.getRootPane().setDefaultButton(loginButton);
        dialog.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke("ESCAPE"), "exit");
        dialog.getRootPane().getActionMap().put("exit", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                dialog.dispose();
                System.exit(0);
            }
        });
        dialog.pack();
        dialog.setLocationRelativeTo(null);
        dialog.setVisible(true);
    }

    private static void showMainWindow(String username) {
        currentOperator = username;
        JFrame frame = new JFrame(text("首页", "Home"));
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setUndecorated(true);
        frame.setResizable(false);

        JPanel menuPanel = new JPanel(new GridLayout(7, 3));
        JButton repositoryButton = new JButton(text("补仓入库 (Alt+1)", "Restock (Alt+1)"));
        JButton needleButton = new JButton(text("换针 (Alt+2)", "Exchange (Alt+2)"));
        JButton scrapButton = new JButton(text("报废 (Alt+3)", "Scrap (Alt+3)"));
        JButton settleButton = new JButton(text("结算 (Alt+4)", "Settlement (Alt+4)"));
        JButton reportButton = new JButton(text("库存报表 (Alt+5)", "Inventory (Alt+5)"));
        JButton warehouseMasterButton = new JButton(text("仓库资料 (Alt+6)", "Warehouses (Alt+6)"));
        JButton needleMasterButton = new JButton(text("针资料 (Alt+7)", "Needles (Alt+7)"));
        JButton employeeMasterButton = new JButton(text("员工资料 (Alt+8)", "Employees (Alt+8)"));
        JButton todayReportButton = new JButton(text("今日换针 (Alt+9)", "Today's Exchanges (Alt+9)"));
        JButton weekReportButton = new JButton(text("本周换针", "This Week"));
        JButton monthReportButton = new JButton(text("本月换针", "This Month"));
        JButton recordButton = new JButton(text("记录区", "Records"));
        JButton rolloverButton = new JButton(text("年度结转", "Year-End Rollover"));
        JButton accountButton = new JButton(text("登录账号", "Accounts"));
        JButton languageButton = new JButton(text("English", "中文"));
        setFixedMenuButtonSize(repositoryButton);
        setFixedMenuButtonSize(needleButton);
        setFixedMenuButtonSize(scrapButton);
        setFixedMenuButtonSize(settleButton);
        setFixedMenuButtonSize(reportButton);
        setFixedMenuButtonSize(warehouseMasterButton);
        setFixedMenuButtonSize(needleMasterButton);
        setFixedMenuButtonSize(employeeMasterButton);
        setFixedMenuButtonSize(todayReportButton);
        setFixedMenuButtonSize(weekReportButton);
        setFixedMenuButtonSize(monthReportButton);
        setFixedMenuButtonSize(recordButton);
        setFixedMenuButtonSize(rolloverButton);
        setFixedMenuButtonSize(accountButton);
        setFixedMenuButtonSize(languageButton);
        JScrollPane tableScrollPane = new JScrollPane();
        JTextField qrInputField = new JTextField();
        JPanel contentPanel = new JPanel(new BorderLayout());
        historyPagerPanel = new JPanel(new BorderLayout());
        historyPagerPanel.setVisible(false);
        contentPanel.add(qrInputField, BorderLayout.NORTH);
        contentPanel.add(tableScrollPane, BorderLayout.CENTER);
        contentPanel.add(historyPagerPanel, BorderLayout.SOUTH);
        String[] activeAction = {"换针"};
        String[] exchangeEmployee = {""};
        String[] exchangeStage = {"employee"};
        boolean isAdmin = isAdminAccount(username);
        if (!isAdmin) {
            repositoryButton.setEnabled(false);
            scrapButton.setEnabled(false);
            settleButton.setEnabled(false);
        }

        repositoryButton.setMnemonic(KeyEvent.VK_1);
        needleButton.setMnemonic(KeyEvent.VK_2);
        scrapButton.setMnemonic(KeyEvent.VK_3);
        settleButton.setMnemonic(KeyEvent.VK_4);
        reportButton.setMnemonic(KeyEvent.VK_5);
        warehouseMasterButton.setMnemonic(KeyEvent.VK_6);
        needleMasterButton.setMnemonic(KeyEvent.VK_7);
        employeeMasterButton.setMnemonic(KeyEvent.VK_8);
        todayReportButton.setMnemonic(KeyEvent.VK_9);
        repositoryButton.addActionListener(event -> {
            activeAction[0] = "补仓";
            qrInputField.setToolTipText(text(
                    "扫描针二维码（针号，可带针名）",
                    "Scan needle QR code (ID, optional name)"));
            qrInputField.setEnabled(true);
            qrInputField.requestFocusInWindow();
            showInventoryTable(tableScrollPane);
        });
        needleButton.addActionListener(event -> {
            activeAction[0] = "换针";
            exchangeEmployee[0] = "";
            exchangeStage[0] = "employee";
            qrInputField.setToolTipText(text(
                    "换针：请先扫描领针人工号",
                    "Exchange: scan employee ID first"));
            qrInputField.setEnabled(true);
            qrInputField.requestFocusInWindow();
            showInventoryTable(tableScrollPane);
        });
        scrapButton.addActionListener(event -> {
            activeAction[0] = "报废";
            qrInputField.setToolTipText(text(
                    "扫描针二维码（坏针出库、报废入库）",
                    "Scan needle QR code (bad to scrap)"));
            qrInputField.setEnabled(true);
            qrInputField.requestFocusInWindow();
            showInventoryTable(tableScrollPane);
        });
        settleButton.addActionListener(event -> {
            qrInputField.setEnabled(false);
            activeAction[0] = "结算";
            if (isAdminAccount(username)) {
                settleInventory(frame, username);
            }
            showSettlementTable(frame, tableScrollPane, historyPagerPanel, 0);
        });
        reportButton.addActionListener(event -> {
            qrInputField.setEnabled(false);
            activeAction[0] = "报表";
            showInventoryTable(tableScrollPane);
        });
        warehouseMasterButton.addActionListener(event -> {
            qrInputField.setEnabled(false);
            showMasterDialog(frame, tableScrollPane, "仓库资料",
                    "仓库表", "库号", "库名");
        });
        needleMasterButton.addActionListener(event -> {
            qrInputField.setEnabled(false);
            showMasterDialog(frame, tableScrollPane, "针资料",
                    "针表", "针号", "针名");
        });
        employeeMasterButton.addActionListener(event -> {
            qrInputField.setEnabled(false);
            showMasterDialog(frame, tableScrollPane, "员工资料",
                    "员工表", "工号", "姓名");
        });
        todayReportButton.addActionListener(event -> {
            qrInputField.setEnabled(false);
            showExchangeReport(tableScrollPane, "day");
        });
        weekReportButton.addActionListener(event -> {
            qrInputField.setEnabled(false);
            showExchangeReport(tableScrollPane, "week");
        });
        monthReportButton.addActionListener(event -> {
            qrInputField.setEnabled(false);
            showExchangeReport(tableScrollPane, "month");
        });
        recordButton.addActionListener(event -> {
            qrInputField.setEnabled(false);
            activeAction[0] = "记录";
            showRecordTable(frame, tableScrollPane, historyPagerPanel, 0);
        });
        rolloverButton.addActionListener(event -> {
            qrInputField.setEnabled(false);
            exportYearEndFiles(frame);
        });
        accountButton.addActionListener(event -> {
            qrInputField.setEnabled(false);
            showAccountDialog(frame);
        });
        languageButton.addActionListener(event -> {
            englishLanguage = !englishLanguage;
            frame.setTitle(text("首页", "Home"));
            repositoryButton.setText(text("补仓入库 (Alt+1)", "Restock (Alt+1)"));
            needleButton.setText(text("换针 (Alt+2)", "Exchange (Alt+2)"));
            scrapButton.setText(text("报废 (Alt+3)", "Scrap (Alt+3)"));
            settleButton.setText(text("结算 (Alt+4)", "Settlement (Alt+4)"));
            reportButton.setText(text("库存报表 (Alt+5)", "Inventory (Alt+5)"));
            warehouseMasterButton.setText(text("仓库资料 (Alt+6)", "Warehouses (Alt+6)"));
            needleMasterButton.setText(text("针资料 (Alt+7)", "Needles (Alt+7)"));
            employeeMasterButton.setText(text("员工资料 (Alt+8)", "Employees (Alt+8)"));
            todayReportButton.setText(text("今日换针 (Alt+9)", "Today's Exchanges (Alt+9)"));
            weekReportButton.setText(text("本周换针", "This Week"));
            monthReportButton.setText(text("本月换针", "This Month"));
            recordButton.setText(text("记录区", "Records"));
            rolloverButton.setText(text("年度结转", "Year-End Rollover"));
            accountButton.setText(text("登录账号", "Accounts"));
            languageButton.setText(text("English", "中文"));
            activeAction[0] = "换针";
            exchangeEmployee[0] = "";
            exchangeStage[0] = "employee";
            qrInputField.setText("");
            qrInputField.setEnabled(true);
            qrInputField.setToolTipText(text(
                    "换针：请先扫描领针人工号",
                    "Exchange: scan employee ID first"));
            statusOperation = "等待操作";
            statusOperationEnglish = "Waiting";
            updateStatusAccount(username);
            updateStatusTimeAndOperation();
            showInventoryTable(tableScrollPane);
            qrInputField.requestFocusInWindow();
        });
        qrInputField.setToolTipText(text(
                "扫描针二维码（针号，可带针名）",
                "Scan needle QR code (needle ID, optional name)"));
        qrInputField.addActionListener(event -> {
            String scanned = qrInputField.getText().trim();
            if (scanned.isEmpty()) {
                JOptionPane.showMessageDialog(frame,
                        text("请扫描二维码。", "Please scan a QR code."),
                        text("输入格式错误", "Invalid Input"),
                        JOptionPane.WARNING_MESSAGE);
                return;
            }
            String[] values = scanned.split(",", -1);
            String code = values[0].trim();
            String needleName = values.length > 1 ? values[1].trim() : "";
            if (code.isEmpty()) {
                JOptionPane.showMessageDialog(frame,
                        text("二维码中没有编号。", "No code was found in the QR data."),
                        text("输入格式错误", "Invalid Input"),
                        JOptionPane.WARNING_MESSAGE);
                return;
            }

            if ("换针".equals(activeAction[0])
                    && "employee".equals(exchangeStage[0])) {
                try {
                    if (!masterCodeExists("员工表", "工号", code)) {
                        JOptionPane.showMessageDialog(frame,
                                text("工号 " + code + " 不存在，请先到“员工资料”中增加该员工。",
                                        "Employee ID " + code + " does not exist. Add the employee in Employee Data."),
                                text("员工资料不存在", "Employee Not Found"),
                                JOptionPane.WARNING_MESSAGE);
                        qrInputField.setText("");
                        qrInputField.requestFocusInWindow();
                        return;
                    }
                    exchangeEmployee[0] = code;
                    exchangeStage[0] = "needle";
                    qrInputField.setToolTipText(text(
                            "换针：领针人 " + code + "，请扫描针二维码",
                            "Exchange: employee " + code + ", scan needle QR code"));
                    showAutoClosingMessageDialog(frame,
                            text("领针人工号已确认：" + code + "，请继续扫描针二维码。",
                                    "Employee ID confirmed: " + code + ". Scan the needle QR code."),
                            text("换针", "Exchange"),
                            JOptionPane.INFORMATION_MESSAGE);
                } catch (SQLException exception) {
                    exception.printStackTrace();
                    JOptionPane.showMessageDialog(frame,
                            "无法确认领针人：" + exception.getMessage(),
                            "换针", JOptionPane.ERROR_MESSAGE);
                }
            } else {
                String needleCode = code;
                if ("补仓".equals(activeAction[0])) {
                    try {
                        if (!masterCodeExists("针表", "针号", needleCode)) {
                            JOptionPane.showMessageDialog(frame,
                                    text("针号 " + needleCode + " 不存在，请先到“针资料”中增加该针。",
                                            "Needle ID " + needleCode + " does not exist. Add it in Needle Data."),
                                    text("针资料不存在", "Needle Not Found"),
                                    JOptionPane.WARNING_MESSAGE);
                            qrInputField.setText("");
                            qrInputField.requestFocusInWindow();
                            return;
                        }
                    } catch (SQLException exception) {
                        exception.printStackTrace();
                        JOptionPane.showMessageDialog(frame,
                                "无法检查针资料：" + exception.getMessage(),
                                "入库失败", JOptionPane.ERROR_MESSAGE);
                        return;
                    }
                    String quantityText = JOptionPane.showInputDialog(frame,
                            text("请输入入库数量（针号：" + needleCode + "）：",
                                    "Enter restock quantity (Needle ID: " + needleCode + "):"),
                            text("批量补仓入库", "Batch Restock"),
                            JOptionPane.QUESTION_MESSAGE);
                    if (quantityText == null) {
                        qrInputField.setText("");
                        qrInputField.requestFocusInWindow();
                        return;
                    }
                    try {
                        int quantity = Integer.parseInt(quantityText.trim());
                        if (quantity <= 0) {
                            JOptionPane.showMessageDialog(frame,
                                    text("入库数量必须是大于 0 的整数。",
                                            "Restock quantity must be an integer greater than 0."),
                                    text("数量错误", "Invalid Quantity"),
                                    JOptionPane.WARNING_MESSAGE);
                        } else {
                            replenish(frame, username, needleCode,
                                    needleName, quantity);
                        }
                    } catch (NumberFormatException exception) {
                        JOptionPane.showMessageDialog(frame,
                                text("请输入有效的整数数量。",
                                        "Please enter a valid integer quantity."),
                                text("数量错误", "Invalid Quantity"),
                                JOptionPane.WARNING_MESSAGE);
                    }
                } else if ("换针".equals(activeAction[0])) {
                    boolean exchanged = exchange(frame, username, exchangeEmployee[0],
                            needleCode, needleName);
                    if (exchanged) {
                        exchangeEmployee[0] = "";
                        exchangeStage[0] = "employee";
                        qrInputField.setToolTipText(text(
                                "换针完成，请扫描下一个领针人工号",
                                "Exchange complete. Scan the next employee ID"));
                        qrInputField.requestFocusInWindow();
                    }
                } else if ("报废".equals(activeAction[0])) {
                    String quantityText = JOptionPane.showInputDialog(frame,
                            text("请输入报废数量（针号：" + needleCode + "）：",
                                    "Enter scrap quantity (Needle ID: " + needleCode + "):"),
                            text("批量报废", "Batch Scrap"),
                            JOptionPane.QUESTION_MESSAGE);
                    if (quantityText == null) {
                        qrInputField.setText("");
                        qrInputField.requestFocusInWindow();
                        return;
                    }
                    try {
                        int quantity = Integer.parseInt(quantityText.trim());
                        if (quantity <= 0) {
                            JOptionPane.showMessageDialog(frame,
                                    text("报废数量必须是大于 0 的整数。",
                                            "Scrap quantity must be an integer greater than 0."),
                                    text("数量错误", "Invalid Quantity"),
                                    JOptionPane.WARNING_MESSAGE);
                        } else {
                            scrap(frame, username, needleCode,
                                    needleName, quantity);
                        }
                    } catch (NumberFormatException exception) {
                        JOptionPane.showMessageDialog(frame,
                                text("请输入有效的整数数量。",
                                        "Please enter a valid integer quantity."),
                                text("数量错误", "Invalid Quantity"),
                                JOptionPane.WARNING_MESSAGE);
                    }
                }
            }

            qrInputField.setText("");
            qrInputField.requestFocusInWindow();
            showInventoryTable(tableScrollPane);
        });

        menuPanel.add(repositoryButton);
        menuPanel.add(needleButton);
        menuPanel.add(scrapButton);
        menuPanel.add(settleButton);
        menuPanel.add(reportButton);
        menuPanel.add(warehouseMasterButton);
        menuPanel.add(needleMasterButton);
        menuPanel.add(employeeMasterButton);
        menuPanel.add(todayReportButton);
        menuPanel.add(weekReportButton);
        menuPanel.add(monthReportButton);
        menuPanel.add(recordButton);
        menuPanel.add(rolloverButton);
        menuPanel.add(accountButton);
        menuPanel.add(languageButton);

        frame.getContentPane().setLayout(new GridBagLayout());
        GridBagConstraints menuConstraints = new GridBagConstraints();
        menuConstraints.gridx = 0;
        menuConstraints.gridy = 0;
        menuConstraints.weightx = 0.2;
        menuConstraints.weighty = 1.0;
        menuConstraints.fill = GridBagConstraints.BOTH;
        frame.getContentPane().add(menuPanel, menuConstraints);

        GridBagConstraints contentConstraints = new GridBagConstraints();
        contentConstraints.gridx = 1;
        contentConstraints.gridy = 0;
        contentConstraints.weightx = 0.8;
        contentConstraints.weighty = 1.0;
        contentConstraints.fill = GridBagConstraints.BOTH;
        frame.getContentPane().add(contentPanel, contentConstraints);

        JPanel statusPanel = new JPanel(new BorderLayout());
        statusPanel.setBorder(javax.swing.BorderFactory.createMatteBorder(
                1, 0, 0, 0, java.awt.Color.LIGHT_GRAY));
        statusLeftLabel = new JLabel();
        statusRightLabel = new JLabel();
        statusLeftLabel.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 10, 6, 10));
        statusRightLabel.setBorder(javax.swing.BorderFactory.createEmptyBorder(6, 10, 6, 10));
        statusRightLabel.setHorizontalAlignment(SwingConstants.RIGHT);
        statusPanel.add(statusLeftLabel, BorderLayout.WEST);
        statusPanel.add(statusRightLabel, BorderLayout.EAST);
        GridBagConstraints statusConstraints = new GridBagConstraints();
        statusConstraints.gridx = 0;
        statusConstraints.gridy = 1;
        statusConstraints.gridwidth = 2;
        statusConstraints.weightx = 1.0;
        statusConstraints.fill = GridBagConstraints.HORIZONTAL;
        frame.getContentPane().add(statusPanel, statusConstraints);

        updateStatusAccount(username);
        statusOperation = "等待操作";
        updateStatusTimeAndOperation();
        if (statusTimer != null) {
            statusTimer.stop();
        }
        statusTimer = new Timer(1000, event -> updateStatusTimeAndOperation());
        statusTimer.start();

        showInventoryTable(tableScrollPane);
        qrInputField.setToolTipText(text(
                "换针：请先扫描领针人工号",
                "Exchange: scan employee ID first"));
        qrInputField.setEnabled(true);
        SwingUtilities.invokeLater(() -> qrInputField.requestFocusInWindow());

        registerShortcut(frame, "repository", KeyEvent.VK_1, repositoryButton);
        registerShortcut(frame, "needle", KeyEvent.VK_2, needleButton);
        registerShortcut(frame, "scrap", KeyEvent.VK_3, scrapButton);
        registerShortcut(frame, "settle", KeyEvent.VK_4, settleButton);
        registerShortcut(frame, "report", KeyEvent.VK_5, reportButton);
        registerShortcut(frame, "warehouseMaster", KeyEvent.VK_6, warehouseMasterButton);
        registerShortcut(frame, "needleMaster", KeyEvent.VK_7, needleMasterButton);
        registerShortcut(frame, "employeeMaster", KeyEvent.VK_8, employeeMasterButton);
        registerShortcut(frame, "todayReport", KeyEvent.VK_9, todayReportButton);

        frame.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke("ESCAPE"), "exit");
        frame.getRootPane().getActionMap().put("exit", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                frame.dispatchEvent(new WindowEvent(frame, WindowEvent.WINDOW_CLOSING));
            }
        });
        Rectangle screenBounds = GraphicsEnvironment
                .getLocalGraphicsEnvironment()
                .getDefaultScreenDevice()
                .getDefaultConfiguration()
                .getBounds();
        frame.setBounds(screenBounds);
        frame.setVisible(true);
    }

    private static boolean masterCodeExists(String tableName,
                                            String codeColumn,
                                            String code) throws SQLException {
        String sql = "SELECT 1 FROM " + quoteIdentifier(tableName)
                + " WHERE " + quoteIdentifier(codeColumn) + " = ?";
        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, code);
            try (ResultSet result = statement.executeQuery()) {
                return result.next();
            }
        }
    }

    private static String getMasterName(Connection connection,
                                        String tableName,
                                        String codeColumn,
                                        String nameColumn,
                                        String code) throws SQLException {
        String sql = "SELECT " + quoteIdentifier(nameColumn)
                + " FROM " + quoteIdentifier(tableName)
                + " WHERE " + quoteIdentifier(codeColumn) + " = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, code);
            try (ResultSet result = statement.executeQuery()) {
                if (result.next()) {
                    String name = result.getString(1);
                    return name == null || name.trim().isEmpty() ? code : name.trim();
                }
            }
        }
        return code;
    }

    private static void ensureEmployee(String employeeCode, String employeeName)
            throws SQLException {
        if (employeeName == null || employeeName.isEmpty()) {
            try (Connection connection = DriverManager.getConnection(DATABASE_URL);
                 PreparedStatement statement = connection.prepareStatement(
                         "INSERT OR IGNORE INTO 员工表 (工号, 姓名) VALUES (?, ?)")) {
                statement.setString(1, employeeCode);
                statement.setString(2, employeeCode);
                statement.executeUpdate();
            }
            return;
        }

        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT OR REPLACE INTO 员工表 (工号, 姓名) VALUES (?, ?)")) {
            statement.setString(1, employeeCode);
            statement.setString(2, employeeName);
            statement.executeUpdate();
        }
    }

    private static void ensureNeedle(String needleCode, String needleName) throws SQLException {
        if (needleName == null || needleName.isEmpty()) {
            try (Connection connection = DriverManager.getConnection(DATABASE_URL);
                 PreparedStatement statement = connection.prepareStatement(
                         "INSERT OR IGNORE INTO 针表 (针号, 针名) VALUES (?, ?)")) {
                statement.setString(1, needleCode);
                statement.setString(2, needleCode);
                statement.executeUpdate();
            }
            return;
        }

        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT OR REPLACE INTO 针表 (针号, 针名) VALUES (?, ?)")) {
            statement.setString(1, needleCode);
            statement.setString(2, needleName);
            statement.executeUpdate();
        }
    }

    private static int getStock(Connection connection, String needleCode,
                                String warehouseCode) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT 数量 FROM 库存表 WHERE 针号 = ? AND 库号 = ?")) {
            statement.setString(1, needleCode);
            statement.setString(2, warehouseCode);
            try (ResultSet result = statement.executeQuery()) {
                return result.next() ? result.getInt("数量") : 0;
            }
        }
    }

    private static void adjustStock(Connection connection, String needleCode,
                                    String warehouseCode, int delta) throws SQLException {
        int nextQuantity = getStock(connection, needleCode, warehouseCode) + delta;
        if (nextQuantity < 0) {
            throw new SQLException("库存不能为负数");
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT OR REPLACE INTO 库存表 (针号, 库号, 数量) VALUES (?, ?, ?)")) {
            statement.setString(1, needleCode);
            statement.setString(2, warehouseCode);
            statement.setInt(3, nextQuantity);
            statement.executeUpdate();
        }
    }

    private static void recordMovement(Connection connection, String action,
                                       String needleCode, String sourceWarehouse,
                                       String targetWarehouse, String operator,
                                       String employeeCode, int quantity)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO 操作记录表 "
                        + "(操作, 针号, 源库号, 目标库号, 数量, 操作时间, 操作员, 工号) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
            statement.setString(1, action);
            statement.setString(2, needleCode);
            statement.setString(3, sourceWarehouse);
            statement.setString(4, targetWarehouse);
            statement.setInt(5, quantity);
            statement.setString(6, LocalDateTime.now().withNano(0).toString());
            statement.setString(7, operator);
            statement.setString(8, employeeCode);
            statement.executeUpdate();
        }
    }

    private static void recordInventoryAudit(Connection connection, String action,
                                              String needleCode,
                                              String sourceWarehouse,
                                              String targetWarehouse,
                                              int quantity,
                                              int beforeQuantity,
                                              int afterQuantity)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO 库存变动记录表 "
                        + "(操作, 针号, 源库号, 目标库号, 数量, 操作时间, "
                        + "操作员, 变动前, 变动后) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
            statement.setString(1, action);
            statement.setString(2, needleCode);
            statement.setString(3, sourceWarehouse);
            statement.setString(4, targetWarehouse);
            statement.setInt(5, quantity);
            statement.setString(6, LocalDateTime.now().withNano(0).toString());
            statement.setString(7, currentOperator);
            statement.setInt(8, beforeQuantity);
            statement.setInt(9, afterQuantity);
            statement.executeUpdate();
        }
    }

    private static void runNeedleActionSimulation() throws SQLException {
        String needleCode = "TEST-001";
        String needleName = "测试针";

        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("DELETE FROM 库存表 WHERE 针号 = '" + needleCode + "'");
            statement.executeUpdate("DELETE FROM 操作记录表 WHERE 针号 = '" + needleCode + "'");
            statement.executeUpdate("DELETE FROM 库存变动记录表 WHERE 针号 = '" + needleCode + "'");
            statement.executeUpdate("DELETE FROM 结算表 WHERE 针号 = '" + needleCode + "'");
            statement.executeUpdate(
                    "DELETE FROM 针表 WHERE 针号 = '" + needleCode + "'");
        }

        replenish(null, "test", needleCode, needleName);
        ensureEmployee("TEST-EMP", "测试员工");
        exchange(null, "test", "TEST-EMP", needleCode, needleName);
        scrap(null, "test", needleCode, needleName);

        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement inventory = connection.prepareStatement(
                     "SELECT 针号, 针名 FROM 针表 WHERE 针号 = ?");
             PreparedStatement movements = connection.prepareStatement(
                     "SELECT 操作, 源库号, 目标库号, 数量, 工号 "
                             + "FROM 操作记录表 WHERE 针号 = ? "
                             + "ORDER BY 记录号")) {
            inventory.setString(1, needleCode);
            try (ResultSet needle = inventory.executeQuery()) {
                if (needle.next()) {
                    System.out.println("针号=" + needle.getString("针号")
                            + "，针名=" + needle.getString("针名"));
                }
            }

            System.out.println("最终库存：好针仓="
                    + getStock(connection, needleCode, "G")
                    + "，坏针仓=" + getStock(connection, needleCode, "B")
                    + "，报废仓=" + getStock(connection, needleCode, "S"));

            movements.setString(1, needleCode);
            try (ResultSet result = movements.executeQuery()) {
                while (result.next()) {
                    String source = result.getString("源库号");
                    if (source == null) {
                        source = "-";
                    }
                    String employeeCode = result.getString("工号");
                    String employeeText = employeeCode == null
                            ? "" : "，领针人工号=" + employeeCode;
                    System.out.println(result.getString("操作")
                            + "：" + source + " -> "
                            + result.getString("目标库号")
                            + "，数量=" + result.getInt("数量")
                            + employeeText);
                }
            }
        }
    }

    private static void replenish(JFrame frame, String operator,
                                  String needleCode, String needleName) {
        replenish(frame, operator, needleCode, needleName, 1);
    }

    private static void replenish(JFrame frame, String operator,
                                  String needleCode, String needleName,
                                  int quantity) {
        try {
            ensureNeedle(needleCode, needleName);
            try (Connection connection = DriverManager.getConnection(DATABASE_URL)) {
                connection.setAutoCommit(false);
                try {
                    adjustStock(connection, needleCode, "G", quantity);
                    recordMovement(connection, "补仓入库", needleCode, null, "G",
                            operator, null, quantity);
                    connection.commit();
                    setStatusOperation("入库：" + needleCode
                            + (needleName == null || needleName.isEmpty()
                                    ? "" : "（" + needleName + "）")
                            + "，数量 " + quantity + " 根",
                            "Restocked: " + needleCode
                                    + (needleName == null || needleName.isEmpty()
                                            ? "" : " (" + needleName + ")")
                                    + ", quantity " + quantity);
                    JOptionPane.showMessageDialog(frame,
                            text("补仓成功：" + quantity + " 条 " + needleCode + " 已入好针仓。",
                                    "Restock complete: " + quantity + " needle(s) " + needleCode
                                            + " added to the good warehouse."),
                            text("补仓入库", "Restock"),
                            JOptionPane.INFORMATION_MESSAGE);
                } catch (SQLException exception) {
                    connection.rollback();
                    throw exception;
                } finally {
                    connection.setAutoCommit(true);
                }
            }
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(frame,
                    text("补仓失败：" + exception.getMessage(),
                            "Restock failed: " + exception.getMessage()),
                    text("补仓入库", "Restock"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private static boolean exchange(JFrame frame, String operator,
                                 String employeeCode, String needleCode,
                                 String needleName) {
        try {
            if (employeeCode == null || employeeCode.trim().isEmpty()) {
                if (frame != null) {
                    JOptionPane.showMessageDialog(frame,
                            text("换针前必须先扫描领针人工号。",
                                    "Scan the employee ID before exchanging a needle."),
                            text("换针", "Exchange"),
                            JOptionPane.WARNING_MESSAGE);
                }
                return false;
            }
            if (!masterCodeExists("员工表", "工号", employeeCode)) {
                if (frame != null) {
                    JOptionPane.showMessageDialog(frame,
                            text("工号 " + employeeCode + " 不存在，请先到“员工资料”中增加该员工。",
                                    "Employee ID " + employeeCode + " does not exist. Add it in Employee Data."),
                            text("员工资料不存在", "Employee Not Found"),
                            JOptionPane.WARNING_MESSAGE);
                }
                return false;
            }
            if (!masterCodeExists("针表", "针号", needleCode)) {
                if (frame != null) {
                    JOptionPane.showMessageDialog(frame,
                            text("针号 " + needleCode + " 不存在，请先到“针资料”中增加该针。",
                                    "Needle ID " + needleCode + " does not exist. Add it in Needle Data."),
                            text("针资料不存在", "Needle Not Found"),
                            JOptionPane.WARNING_MESSAGE);
                }
                return false;
            }
            try (Connection connection = DriverManager.getConnection(DATABASE_URL)) {
                connection.setAutoCommit(false);
                try {
                    int goodStock = getStock(connection, needleCode, "G");
                    if (goodStock <= 0) {
                        JOptionPane.showMessageDialog(frame,
                                text("好针仓库存不足，针号：" + needleCode,
                                        "Good warehouse stock is insufficient. Needle ID: " + needleCode),
                                text("库存不足，请补仓", "Insufficient Stock"),
                                JOptionPane.WARNING_MESSAGE);
                        connection.rollback();
                        return false;
                    }
                    adjustStock(connection, needleCode, "G", -1);
                    adjustStock(connection, needleCode, "B", 1);
                    recordMovement(connection, "换针", needleCode, "G", "B",
                            operator, employeeCode, 1);
                    connection.commit();
                    String employeeName = getMasterName(connection, "员工表",
                            "工号", "姓名", employeeCode);
                    String needleNameText = getMasterName(connection, "针表",
                            "针号", "针名", needleCode);
                    setStatusOperation("换针：领针人 " + employeeName
                            + "（" + employeeCode + "），针 " + needleCode
                            + (needleNameText.isEmpty()
                                    ? "" : "（" + needleNameText + "）")
                            + "，数量 1 根",
                            "Exchange: employee " + employeeName
                                    + " (" + employeeCode + "), needle " + needleCode
                                    + (needleNameText.isEmpty()
                                            ? "" : " (" + needleNameText + ")")
                                    + ", quantity 1");
                    showAutoClosingMessageDialog(frame,
                            text("换针完成：领针人工号 " + employeeCode
                                    + "，好针出库 1，坏针入库 1。",
                                    "Exchange complete: employee ID " + employeeCode
                                            + ", 1 good needle issued and 1 bad needle received."),
                            text("换针", "Exchange"),
                            JOptionPane.INFORMATION_MESSAGE);
                    return true;
                } catch (SQLException exception) {
                    connection.rollback();
                    throw exception;
                } finally {
                    connection.setAutoCommit(true);
                }
            }
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(frame,
                    text("换针失败：" + exception.getMessage(),
                            "Exchange failed: " + exception.getMessage()),
                    text("换针", "Exchange"),
                    JOptionPane.ERROR_MESSAGE);
        }
        return false;
    }

    private static void scrap(JFrame frame, String operator,
                              String needleCode, String needleName) {
        scrap(frame, operator, needleCode, needleName, 1);
    }

    private static void scrap(JFrame frame, String operator,
                              String needleCode, String needleName,
                              int quantity) {
        try {
            if (!masterCodeExists("针表", "针号", needleCode)) {
                if (frame != null) {
                    JOptionPane.showMessageDialog(frame,
                            text("针号 " + needleCode + " 不存在，请先到“针资料”中增加该针。",
                                    "Needle ID " + needleCode + " does not exist. Add it in Needle Data."),
                            text("针资料不存在", "Needle Not Found"),
                            JOptionPane.WARNING_MESSAGE);
                }
                return;
            }
            try (Connection connection = DriverManager.getConnection(DATABASE_URL)) {
                connection.setAutoCommit(false);
                try {
                    int badStock = getStock(connection, needleCode, "B");
                    if (badStock < quantity) {
                        JOptionPane.showMessageDialog(frame,
                                text("坏针仓库存不足，针号：" + needleCode
                                                + "，需要 " + quantity
                                                + " 条，当前有 " + badStock + " 条。",
                                        "Bad warehouse stock is insufficient. Needle ID: " + needleCode
                                                + ", required " + quantity
                                                + ", available " + badStock + "."),
                                text("库存不足", "Insufficient Stock"),
                                JOptionPane.WARNING_MESSAGE);
                        connection.rollback();
                        return;
                    }
                    adjustStock(connection, needleCode, "B", -quantity);
                    adjustStock(connection, needleCode, "S", quantity);
                    recordMovement(connection, "报废", needleCode, "B", "S",
                            operator, null, quantity);
                    connection.commit();
                    setStatusOperation("报废：" + needleCode
                            + (needleName == null || needleName.isEmpty()
                                    ? "" : "（" + needleName + "）")
                            + "，数量 " + quantity + " 根",
                            "Scrapped: " + needleCode
                                    + (needleName == null || needleName.isEmpty()
                                            ? "" : " (" + needleName + ")")
                                    + ", quantity " + quantity);
                    JOptionPane.showMessageDialog(frame,
                            text("报废完成：坏针出库 " + quantity
                                    + "，报废入库 " + quantity + "。",
                                    "Scrap complete: " + quantity + " bad needle(s) issued"
                                            + " and " + quantity + " scrap needle(s) received."),
                            text("报废", "Scrap"),
                            JOptionPane.INFORMATION_MESSAGE);
                } catch (SQLException exception) {
                    connection.rollback();
                    throw exception;
                } finally {
                    connection.setAutoCommit(true);
                }
            }
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(frame,
                    text("报废失败：" + exception.getMessage(),
                            "Scrap failed: " + exception.getMessage()),
                    text("报废", "Scrap"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void settleInventory(JFrame frame, String operator) {
        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             Statement statement = connection.createStatement()) {
            ResultSet needleResult = statement.executeQuery(
                    "SELECT 针号 FROM 针表 UNION SELECT 针号 FROM 操作记录表");
            while (needleResult.next()) {
                String needleCode = needleResult.getString("针号");
                int goodOut = countMovement(connection, "换针", needleCode, "G", "B");
                int badIn = countMovement(connection, "换针", needleCode, "G", "B");
                int badOut = countMovement(connection, "报废", needleCode, "B", "S");
                int scrapIn = countMovement(connection, "报废", needleCode, "B", "S");
                String balanced = (goodOut == badIn && badOut == scrapIn) ? "结平" : "未结平";

                try (PreparedStatement insert = connection.prepareStatement(
                        "INSERT INTO 结算表 "
                                + "(针号, 好针出库, 坏针入库, 坏针出库, 报废入库, "
                                + "是否结平, 结算时间, 操作员) "
                                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
                    insert.setString(1, needleCode);
                    insert.setInt(2, goodOut);
                    insert.setInt(3, badIn);
                    insert.setInt(4, badOut);
                    insert.setInt(5, scrapIn);
                    insert.setString(6, balanced);
                    insert.setString(7, LocalDateTime.now().withNano(0).toString());
                    insert.setString(8, operator);
                    insert.executeUpdate();
                }
            }

            JOptionPane.showMessageDialog(frame,
                    "结算已完成。结平规则：好针出库=坏针入库，坏针出库=报废入库。",
                    "结算", JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(frame,
                    "结算失败：" + exception.getMessage(),
                    "结算", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static int countMovement(Connection connection, String action,
                                     String needleCode, String sourceWarehouse,
                                     String targetWarehouse) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COALESCE(SUM(数量), 0) AS 总数 "
                        + "FROM 操作记录表 "
                        + "WHERE 操作 = ? AND 针号 = ? "
                        + "AND 源库号 = ? "
                        + "AND 目标库号 = ?")) {
            statement.setString(1, action);
            statement.setString(2, needleCode);
            statement.setString(3, sourceWarehouse);
            statement.setString(4, targetWarehouse);
            try (ResultSet result = statement.executeQuery()) {
                return result.getInt("总数");
            }
        }
    }

    private static void showAccountDialog(JFrame frame) {
        JDialog dialog = new JDialog(frame,
                text("登录账号管理", "Account Management"), true);
        JPanel panel = new JPanel(new BorderLayout(8, 8));

        JPanel inputPanel = new JPanel(new GridLayout(4, 2, 6, 6));
        JTextField usernameField = new JTextField();
        JPasswordField passwordField = new JPasswordField();
        JPasswordField confirmPasswordField = new JPasswordField();
        JButton addButton = new JButton(text("添加账号", "Add Account"));
        JButton modifyButton = new JButton(text("修改账号", "Change Password"));
        JButton deleteButton = new JButton(text("删除账号", "Delete Account"));
        JButton importButton = new JButton(text("CSV 导入", "Import CSV"));
        JButton closeButton = new JButton(text("关闭", "Close"));
        boolean isAdmin = isAdminAccount(currentOperator);
        modifyButton.setEnabled(!isAdmin);
        deleteButton.setEnabled(false);
        importButton.setEnabled(isAdmin);
        importButton.setToolTipText(
                text("CSV格式：登录账号,密码,角色（角色可为管理员或普通换针员）",
                        "CSV format: account,password,role (administrator or operator)"));
        if (!isAdmin) {
            addButton.setEnabled(false);
            usernameField.setText(currentOperator);
            usernameField.setEnabled(false);
        }

        inputPanel.add(new JLabel(text("用户名：", "Username:")));
        inputPanel.add(usernameField);
        inputPanel.add(new JLabel(text("密码：", "Password:")));
        inputPanel.add(passwordField);
        inputPanel.add(new JLabel(text("确认密码：", "Confirm Password:")));
        inputPanel.add(confirmPasswordField);
        inputPanel.add(addButton);
        inputPanel.add(modifyButton);

        JPanel actionPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        actionPanel.add(deleteButton);
        actionPanel.add(importButton);
        actionPanel.add(closeButton);

        JScrollPane accountTable = new JScrollPane();
        panel.add(inputPanel, BorderLayout.NORTH);
        panel.add(accountTable, BorderLayout.CENTER);
        panel.add(actionPanel, BorderLayout.SOUTH);

        JTable[] accountTableRef = {showAccountTable(accountTable, isAdmin, currentOperator)};
        bindAccountSelection(accountTableRef[0], deleteButton, modifyButton, isAdmin, currentOperator);

        deleteButton.addActionListener(event -> {
            if (!isAdmin) {
                JOptionPane.showMessageDialog(dialog,
                        text("只有管理员可以删除普通换针员账号。",
                                "Only administrators can delete operator accounts."),
                        text("删除失败", "Delete Failed"),
                        JOptionPane.WARNING_MESSAGE);
                return;
            }
            JTable accountTableView = accountTableRef[0];
            int viewRow = accountTableView.getSelectedRow();
            if (viewRow < 0) {
                return;
            }
            int modelRow = accountTableView.convertRowIndexToModel(viewRow);
            String username = accountTableView.getModel()
                    .getValueAt(modelRow, 0).toString();
            int choice = JOptionPane.showConfirmDialog(dialog,
                    text("确定删除普通换针员账号：" + username + " 吗？",
                            "Delete operator account " + username + "?"),
                    text("删除账号", "Delete Account"),
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE);
            if (choice != JOptionPane.YES_OPTION) {
                return;
            }
            if (deleteOperatorAccount(username, currentOperator)) {
                JOptionPane.showMessageDialog(dialog,
                        text("账号已删除：" + username,
                                "Account deleted: " + username),
                        text("删除成功", "Deleted Successfully"),
                        JOptionPane.INFORMATION_MESSAGE);
                accountTableRef[0] = showAccountTable(accountTable, isAdmin, currentOperator);
                bindAccountSelection(accountTableRef[0], deleteButton, modifyButton, isAdmin, currentOperator);
                deleteButton.setEnabled(false);
            } else {
                JOptionPane.showMessageDialog(dialog,
                        text("只能删除普通换针员账号。",
                                "Only operator accounts can be deleted."),
                        text("删除失败", "Delete Failed"),
                        JOptionPane.WARNING_MESSAGE);
            }
        });

        addButton.addActionListener(event -> {
            String username = usernameField.getText().trim();
            char[] password = passwordField.getPassword();
            char[] confirmPassword = confirmPasswordField.getPassword();
            try {
                if (username.isEmpty()) {
                    JOptionPane.showMessageDialog(dialog,
                            text("请输入用户名。", "Please enter a username."),
                            text("添加账号", "Add Account"),
                            JOptionPane.WARNING_MESSAGE);
                    usernameField.requestFocusInWindow();
                    return;
                }
                if (password.length == 0) {
                    JOptionPane.showMessageDialog(dialog,
                            text("请输入密码。", "Please enter a password."),
                            text("添加账号", "Add Account"),
                            JOptionPane.WARNING_MESSAGE);
                    passwordField.requestFocusInWindow();
                    return;
                }
                if (!Arrays.equals(password, confirmPassword)) {
                    JOptionPane.showMessageDialog(dialog,
                            text("两次输入的密码不一致。",
                                    "The two passwords do not match."),
                            text("添加账号", "Add Account"),
                            JOptionPane.WARNING_MESSAGE);
                    confirmPasswordField.requestFocusInWindow();
                    return;
                }
                if (addLoginAccount(username, password)) {
                    JOptionPane.showMessageDialog(dialog,
                            text("登录账号已添加：" + username,
                                    "Account added: " + username),
                            text("添加成功", "Added Successfully"),
                            JOptionPane.INFORMATION_MESSAGE);
                    usernameField.setText("");
                    passwordField.setText("");
                    confirmPasswordField.setText("");
                    accountTableRef[0] = showAccountTable(accountTable, isAdmin, currentOperator);
                    bindAccountSelection(accountTableRef[0], deleteButton, modifyButton, isAdmin, currentOperator);
                    deleteButton.setEnabled(false);
                    usernameField.requestFocusInWindow();
                } else {
                    JOptionPane.showMessageDialog(dialog,
                            text("用户名已存在。",
                                    "The username already exists."),
                            text("添加账号", "Add Account"),
                            JOptionPane.WARNING_MESSAGE);
                    usernameField.requestFocusInWindow();
                }
            } catch (SQLException | GeneralSecurityException exception) {
                exception.printStackTrace();
                JOptionPane.showMessageDialog(dialog,
                        text("添加账号失败：" + exception.getMessage(),
                                "Failed to add account: " + exception.getMessage()),
                        text("添加账号", "Add Account"),
                        JOptionPane.ERROR_MESSAGE);
            } finally {
                Arrays.fill(password, '\0');
                Arrays.fill(confirmPassword, '\0');
            }
        });

        modifyButton.addActionListener(event -> {
            String username;
            if (isAdmin) {
                int viewRow = accountTableRef[0].getSelectedRow();
                if (viewRow < 0) {
                    JOptionPane.showMessageDialog(dialog,
                            text("请选择要修改密码的账号。",
                                    "Select an account to change its password."),
                            text("修改密码", "Change Password"),
                            JOptionPane.WARNING_MESSAGE);
                    return;
                }
                int modelRow = accountTableRef[0].convertRowIndexToModel(viewRow);
                username = accountTableRef[0].getModel()
                        .getValueAt(modelRow, 0).toString();
            } else {
                username = currentOperator;
            }

            char[] password = passwordField.getPassword();
            char[] confirmPassword = confirmPasswordField.getPassword();
            try {
                if (password.length == 0) {
                    JOptionPane.showMessageDialog(dialog,
                            text("请输入新密码。",
                                    "Please enter a new password."),
                            text("修改密码", "Change Password"),
                            JOptionPane.WARNING_MESSAGE);
                    passwordField.requestFocusInWindow();
                    return;
                }
                if (!Arrays.equals(password, confirmPassword)) {
                    JOptionPane.showMessageDialog(dialog,
                            text("两次输入的密码不一致。",
                                    "The two passwords do not match."),
                            text("修改密码", "Change Password"),
                            JOptionPane.WARNING_MESSAGE);
                    confirmPasswordField.requestFocusInWindow();
                    return;
                }
                if (updateLoginPassword(username, password)) {
                    JOptionPane.showMessageDialog(dialog,
                            text("已修改账号密码：" + username,
                                    "Password changed for account: " + username),
                            text("修改成功", "Modified Successfully"),
                            JOptionPane.INFORMATION_MESSAGE);
                    passwordField.setText("");
                    confirmPasswordField.setText("");
                    (isAdmin ? usernameField : passwordField).requestFocusInWindow();
                } else {
                    JOptionPane.showMessageDialog(dialog,
                            text("账号不存在：" + username,
                                    "Account does not exist: " + username),
                            text("修改失败", "Modify Failed"),
                            JOptionPane.WARNING_MESSAGE);
                }
            } catch (SQLException | GeneralSecurityException exception) {
                exception.printStackTrace();
                JOptionPane.showMessageDialog(dialog,
                        text("修改密码失败：" + exception.getMessage(),
                                "Failed to change password: " + exception.getMessage()),
                        text("修改失败", "Modify Failed"),
                        JOptionPane.ERROR_MESSAGE);
            } finally {
                Arrays.fill(password, '\0');
                Arrays.fill(confirmPassword, '\0');
            }
        });

        importButton.addActionListener(event -> {
            if (!isAdmin) {
                return;
            }
            importLoginAccounts(dialog);
            accountTableRef[0] = showAccountTable(accountTable, true, currentOperator);
            bindAccountSelection(accountTableRef[0], deleteButton, modifyButton, true,
                    currentOperator);
            deleteButton.setEnabled(false);
        });

        closeButton.addActionListener(event -> dialog.dispose());
        dialog.setContentPane(panel);
        dialog.getRootPane().setDefaultButton(isAdmin ? addButton : modifyButton);
        dialog.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke("ESCAPE"), "closeAccountDialog");
        dialog.getRootPane().getActionMap().put("closeAccountDialog",
                new AbstractAction() {
                    @Override
                    public void actionPerformed(ActionEvent event) {
                        dialog.dispose();
                    }
                });
        usernameField.addActionListener(event -> passwordField.requestFocusInWindow());
        passwordField.addActionListener(event -> confirmPasswordField.requestFocusInWindow());
        confirmPasswordField.addActionListener(event -> {
            if (isAdmin) {
                addButton.doClick();
            } else {
                modifyButton.doClick();
            }
        });
        dialog.setSize(700, 480);
        dialog.setLocationRelativeTo(frame);
        dialog.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent event) {
                SwingUtilities.invokeLater(() ->
                        (isAdmin ? usernameField : passwordField).requestFocusInWindow());
            }
        });
        dialog.setVisible(true);
    }

    private static boolean addLoginAccount(String username, char[] password)
            throws SQLException, GeneralSecurityException {
        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement findAccount = connection.prepareStatement(
                     "SELECT 1 FROM accounts WHERE username = ?")) {
            findAccount.setString(1, username);
            try (ResultSet result = findAccount.executeQuery()) {
                if (result.next()) {
                    return false;
                }
            }
        }

        byte[] salt = createSalt();
        byte[] hash = hashPassword(password, salt);
        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement insertAccount = connection.prepareStatement(
                     "INSERT INTO accounts (username, password_hash, salt, role) "
                             + "VALUES (?, ?, ?, ?)")) {
            insertAccount.setString(1, username);
            insertAccount.setString(2, Base64.getEncoder().encodeToString(hash));
            insertAccount.setString(3, Base64.getEncoder().encodeToString(salt));
            insertAccount.setString(4, "operator");
            insertAccount.executeUpdate();
            return true;
        }
    }

    private static void importLoginAccounts(JDialog dialog) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("导入登录账号 CSV");
        if (chooser.showOpenDialog(dialog) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File file = chooser.getSelectedFile();
        int importedCount = 0;
        int skippedCount = 0;
        boolean firstLine = true;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(
                        new FileInputStream(file), StandardCharsets.UTF_8))) {
            try (Connection connection = DriverManager.getConnection(DATABASE_URL);
                 PreparedStatement findAccount = connection.prepareStatement(
                         "SELECT 1 FROM accounts WHERE username = ?");
                 PreparedStatement insertAccount = connection.prepareStatement(
                         "INSERT INTO accounts "
                                 + "(username, password_hash, salt, role) "
                                 + "VALUES (?, ?, ?, ?)")) {
                connection.setAutoCommit(false);
                String line;
                try {
                    while ((line = reader.readLine()) != null) {
                        line = line.trim();
                        if (line.isEmpty()) {
                            continue;
                        }
                        if (line.charAt(0) == '\ufeff') {
                            line = line.substring(1);
                        }
                        String[] values = parseCsvLine(line);
                        if (firstLine
                                && (("登录账号".equals(values[0].trim())
                                        && "密码".equals(values[1].trim()))
                                || ("username".equalsIgnoreCase(values[0].trim())
                                        && "password".equalsIgnoreCase(values[1].trim())))) {
                            firstLine = false;
                            continue;
                        }
                        firstLine = false;
                        if (values.length < 2) {
                            continue;
                        }

                        String username = values[0].trim();
                        char[] password = values[1].toCharArray();
                        if (username.isEmpty() || password.length == 0) {
                            Arrays.fill(password, '\0');
                            skippedCount++;
                            continue;
                        }

                        String role = values.length >= 3
                                ? normalizeAccountRole(values[2].trim())
                                : "operator";
                        findAccount.setString(1, username);
                        try (ResultSet result = findAccount.executeQuery()) {
                            if (result.next()) {
                                Arrays.fill(password, '\0');
                                skippedCount++;
                                continue;
                            }
                        }

                        byte[] salt = createSalt();
                        byte[] hash = hashPassword(password, salt);
                        Arrays.fill(password, '\0');
                        insertAccount.setString(1, username);
                        insertAccount.setString(2,
                                Base64.getEncoder().encodeToString(hash));
                        insertAccount.setString(3,
                                Base64.getEncoder().encodeToString(salt));
                        insertAccount.setString(4, role);
                        insertAccount.executeUpdate();
                        importedCount++;
                    }
                    connection.commit();
                } catch (SQLException
                        | GeneralSecurityException
                        | IllegalArgumentException exception) {
                    connection.rollback();
                    throw exception;
                } finally {
                    connection.setAutoCommit(true);
                }
            }
            JOptionPane.showMessageDialog(dialog,
                    "账号导入完成：新增 " + importedCount
                            + " 个，跳过 " + skippedCount + " 个。",
                    "导入完成", JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException | SQLException | GeneralSecurityException
                | IllegalArgumentException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(dialog,
                    "导入登录账号失败：" + exception.getMessage(),
                    "导入失败", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static String normalizeAccountRole(String role) {
        if ("admin".equalsIgnoreCase(role)
                || "管理员".equals(role)
                || "administrator".equalsIgnoreCase(role)) {
            return "admin";
        }
        if ("operator".equalsIgnoreCase(role)
                || "普通换针员".equals(role)
                || "换针员".equals(role)
                || role.isEmpty()) {
            return "operator";
        }
        throw new IllegalArgumentException("角色只能是管理员或普通换针员：" + role);
    }

    private static boolean updateLoginPassword(String username, char[] password)
            throws SQLException, GeneralSecurityException {
        if (username == null || username.trim().isEmpty() || password.length == 0) {
            return false;
        }
        byte[] salt = createSalt();
        byte[] hash = hashPassword(password, salt);
        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE accounts SET password_hash = ?, salt = ? "
                             + "WHERE username = ?")) {
            statement.setString(1, Base64.getEncoder().encodeToString(hash));
            statement.setString(2, Base64.getEncoder().encodeToString(salt));
            statement.setString(3, username);
            return statement.executeUpdate() == 1;
        }
    }

    private static JTable showAccountTable(JScrollPane scrollPane,
                                           boolean isAdmin,
                                           String currentUsername) {
        Vector<String> columns = new Vector<>(Arrays.asList(
                text("用户名", "Username"), text("角色", "Role")));
        Vector<Vector<Object>> rows = new Vector<>();
        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(
                     isAdmin
                             ? "SELECT username, role FROM accounts ORDER BY username"
                             : "SELECT username, role FROM accounts "
                                     + "WHERE username = ? ORDER BY username")) {
            if (!isAdmin) {
                statement.setString(1, currentUsername);
            }
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    Vector<Object> row = new Vector<>();
                    row.add(result.getString("username"));
                    String role = result.getString("role");
                    row.add("admin".equals(role)
                            ? text("管理员", "Administrator")
                            : text("普通换针员", "Operator"));
                    rows.add(row);
                }
            }
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(scrollPane,
                    "无法读取登录账号：" + exception.getMessage(),
                    "读取失败", JOptionPane.ERROR_MESSAGE);
        }

        JTable table = new JTable(new DefaultTableModel(rows, columns) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        });
        table.setFillsViewportHeight(true);
        table.setRowHeight(24);
        table.getTableHeader().setReorderingAllowed(false);
        table.setAutoCreateRowSorter(true);
        scrollPane.setViewportView(table);
        scrollPane.setBorder(javax.swing.BorderFactory.createTitledBorder(
                text("登录账号（管理员可删除普通换针员）",
                        "Accounts (Administrators can delete operators)")));
        return table;
    }

    private static void bindAccountSelection(JTable table,
                                             JButton deleteButton,
                                             JButton modifyButton,
                                             boolean isAdmin,
                                             String currentUsername) {
        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                int viewRow = table.getSelectedRow();
                if (viewRow < 0) {
                    deleteButton.setEnabled(false);
                    modifyButton.setEnabled(!isAdmin);
                    return;
                }
                int modelRow = table.convertRowIndexToModel(viewRow);
                Object role = table.getModel().getValueAt(modelRow, 1);
                String roleText = role == null ? "" : role.toString();
                deleteButton.setEnabled(isAdmin
                        && ("普通换针员".equals(roleText)
                        || "Operator".equals(roleText)));
                String selectedUsername = table.getModel().getValueAt(modelRow, 0).toString();
                modifyButton.setEnabled(!isAdmin
                        ? currentUsername.equals(selectedUsername)
                        : true);
            }
        });
    }

    private static boolean deleteOperatorAccount(String username,
                                                 String currentUsername) {
        if (username == null || username.trim().isEmpty()
                || username.equals(currentUsername)
                || "test".equals(username)
                || !isAdminAccount(currentUsername)) {
            return false;
        }
        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(
                     "DELETE FROM accounts WHERE username = ? AND role = 'operator' "
                             + "AND username <> ?")) {
            statement.setString(1, username);
            statement.setString(2, currentUsername);
            return statement.executeUpdate() == 1;
        } catch (SQLException exception) {
            exception.printStackTrace();
            return false;
        }
    }

    private static void showMasterDialog(JFrame frame,
                                         JScrollPane tableScrollPane,
                                         String title,
                                         String tableName,
                                         String codeColumn,
                                         String nameColumn) {
        String dialogTitle = masterTableName(tableName);
        JDialog dialog = new JDialog(frame, dialogTitle, true);
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        JPanel inputPanel = new JPanel(new GridLayout(3, 2, 6, 6));
        JTextField codeField = new JTextField();
        JTextField nameField = new JTextField();
        JButton saveButton = new JButton(text("保存", "Save"));
        JButton importButton = new JButton(text("CSV 导入", "Import CSV"));
        JButton closeButton = new JButton(text("关闭", "Close"));
        boolean isAdmin = isAdminAccount(currentOperator);
        saveButton.setEnabled(isAdmin);
        importButton.setEnabled(isAdmin);

        inputPanel.add(new JLabel(masterCodeLabel(codeColumn) + (englishLanguage ? ":" : "：")));
        inputPanel.add(codeField);
        inputPanel.add(new JLabel(masterNameLabel(nameColumn) + (englishLanguage ? ":" : "：")));
        inputPanel.add(nameField);
        inputPanel.add(saveButton);
        inputPanel.add(importButton);

        JScrollPane dialogTable = new JScrollPane();
        showBusinessTable(dialogTable, new String[]{tableName, codeColumn, nameColumn});
        panel.add(inputPanel, BorderLayout.NORTH);
        panel.add(dialogTable, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(closeButton);
        panel.add(buttons, BorderLayout.SOUTH);

        saveButton.addActionListener(event -> {
            String code = codeField.getText().trim();
            String name = nameField.getText().trim();
            if (code.isEmpty()) {
                JOptionPane.showMessageDialog(dialog,
                        text("请输入" + masterCodeLabel(codeColumn) + "。",
                                "Please enter " + masterCodeLabel(codeColumn) + "."),
                        text("资料输入", "Data Entry"), JOptionPane.WARNING_MESSAGE);
                codeField.requestFocusInWindow();
                return;
            }
            upsertBusinessRow(tableName, codeColumn, nameColumn, code, name);
            codeField.setText("");
            nameField.setText("");
            codeField.requestFocusInWindow();
            showBusinessTable(dialogTable,
                    new String[]{tableName, codeColumn, nameColumn});
            showBusinessTable(tableScrollPane,
                    new String[]{tableName, codeColumn, nameColumn});
        });
        codeField.addActionListener(event -> nameField.requestFocusInWindow());
        nameField.addActionListener(event -> saveButton.doClick());
        importButton.addActionListener(event -> {
            importMasterCsv(frame, tableName, codeColumn, nameColumn);
            showBusinessTable(dialogTable,
                    new String[]{tableName, codeColumn, nameColumn});
            showBusinessTable(tableScrollPane,
                    new String[]{tableName, codeColumn, nameColumn});
        });
        closeButton.addActionListener(event -> dialog.dispose());

        dialog.setContentPane(panel);
        dialog.getRootPane().setDefaultButton(saveButton);
        dialog.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke("ESCAPE"), "closeMasterDialog");
        dialog.getRootPane().getActionMap().put("closeMasterDialog",
                new AbstractAction() {
                    @Override
                    public void actionPerformed(ActionEvent event) {
                        dialog.dispose();
                    }
                });
        dialog.setSize(700, 480);
        dialog.setLocationRelativeTo(frame);
        dialog.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowOpened(WindowEvent event) {
                SwingUtilities.invokeLater(() -> codeField.requestFocusInWindow());
            }
        });
        dialog.setVisible(true);
    }

    private static void importMasterCsv(JFrame frame,
                                        String tableName,
                                        String codeColumn,
                                        String nameColumn) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(text("导入 " + masterTableName(tableName) + " CSV",
                "Import " + masterTableName(tableName) + " CSV"));
        if (chooser.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File file = chooser.getSelectedFile();
        int importedCount = 0;
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            String line;
            boolean firstLine = true;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) {
                    continue;
                }
                if (line.charAt(0) == '\ufeff') {
                    line = line.substring(1);
                }
                String[] values = parseCsvLine(line);
                if (values.length < 2) {
                    continue;
                }
                String code = values[0].trim();
                String name = values[1].trim();
                if (firstLine
                        && code.equals(codeColumn)
                        && name.equals(nameColumn)) {
                    firstLine = false;
                    continue;
                }
                firstLine = false;
                if (!code.isEmpty()) {
                    upsertBusinessRow(tableName, codeColumn, nameColumn, code, name);
                    importedCount++;
                }
            }
            JOptionPane.showMessageDialog(frame,
                    text("已导入 " + importedCount + " 条" + masterTableName(tableName) + "资料。",
                            "Imported " + importedCount + " " + masterTableName(tableName) + " record(s)."),
                    text("导入完成", "Import Complete"), JOptionPane.INFORMATION_MESSAGE);
        } catch (IOException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(frame,
                    text("无法读取CSV文件：" + exception.getMessage(),
                            "Unable to read CSV file: " + exception.getMessage()),
                    text("导入失败", "Import Failed"), JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void showExchangeReport(JScrollPane scrollPane, String period) {
        hideHistoryPager();
        LocalDate today = LocalDate.now();
        LocalDate startDate = today;
        LocalDate endDate = today;
        String periodName = text("当日", "Today");
        if ("week".equals(period)) {
            startDate = today.with(DayOfWeek.MONDAY);
            periodName = text("本周", "This Week");
        } else if ("month".equals(period)) {
            startDate = today.withDayOfMonth(1);
            periodName = text("本月", "This Month");
        }
        final LocalDate exportStartDate = startDate;
        final LocalDate exportEndDate = endDate;

        Vector<String> columns = new Vector<>(Arrays.asList(
                text("记录号", "Record ID"),
                text("操作时间", "Time"),
                text("工号", "Employee ID"),
                text("姓名", "Name"),
                text("针号", "Needle ID"),
                text("针名", "Needle Name"),
                text("数量", "Quantity"),
                text("操作员", "Operator")));
        Vector<Vector<Object>> rows = new Vector<>();
        String sql = "SELECT o.记录号, o.操作时间, o.工号, e.姓名, "
                + "o.针号, n.针名, o.数量, o.操作员 "
                + "FROM 操作记录表 o "
                + "LEFT JOIN 员工表 e ON e.工号 = o.工号 "
                + "LEFT JOIN 针表 n ON n.针号 = o.针号 "
                + "WHERE o.操作 = '换针' "
                + "AND substr(o.操作时间, 1, 10) >= ? "
                + "AND substr(o.操作时间, 1, 10) <= ? "
                + "ORDER BY o.记录号 DESC";

        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, startDate.toString());
            statement.setString(2, endDate.toString());
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    Vector<Object> row = new Vector<>();
                    row.add(result.getInt("记录号"));
                    row.add(result.getString("操作时间"));
                    row.add(result.getString("工号"));
                    row.add(result.getString("姓名"));
                    row.add(result.getString("针号"));
                    row.add(result.getString("针名"));
                    row.add(result.getInt("数量"));
                    row.add(result.getString("操作员"));
                    rows.add(row);
                }
            }
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(scrollPane,
                    "无法读取换针报表：" + exception.getMessage(),
                    "读取失败", JOptionPane.ERROR_MESSAGE);
        }

        JTable table = new JTable(new DefaultTableModel(rows, columns) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        });
        table.setFillsViewportHeight(true);
        table.setRowHeight(24);
        table.getTableHeader().setReorderingAllowed(false);

        JPopupMenu popupMenu = new JPopupMenu();
        JMenuItem exportItem = new JMenuItem(
                text("导出换针记录 CSV", "Export Exchange Records CSV"));
        popupMenu.add(exportItem);
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                if (event.isPopupTrigger()) {
                    popupMenu.show(table, event.getX(), event.getY());
                }
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                if (event.isPopupTrigger()) {
                    popupMenu.show(table, event.getX(), event.getY());
                }
            }
        });
        exportItem.addActionListener(event ->
                exportExchangeReportCsv(scrollPane, period, exportStartDate, exportEndDate));

        scrollPane.setViewportView(table);
        scrollPane.setBorder(javax.swing.BorderFactory.createTitledBorder(
                periodName + "换针记录"));
    }

    private static void showHistoryPager(JPanel pagerPanel, int page, boolean hasPrevious,
                                        boolean hasNext, Runnable previousAction,
                                        Runnable nextAction) {
        if (pagerPanel == null) {
            return;
        }
        pagerPanel.removeAll();
        JButton previousButton = new JButton(text("上一页", "Previous"));
        JButton nextButton = new JButton(text("下一页", "Next"));
        previousButton.setEnabled(hasPrevious);
        nextButton.setEnabled(hasNext);
        previousButton.addActionListener(event -> previousAction.run());
        nextButton.addActionListener(event -> nextAction.run());

        JPanel navigationPanel = new JPanel(new FlowLayout(FlowLayout.CENTER, 8, 4));
        navigationPanel.add(previousButton);
        navigationPanel.add(new JLabel(text(
                "第 " + (page + 1) + " 页（每页 " + HISTORY_PAGE_SIZE + " 条）",
                "Page " + (page + 1) + " (" + HISTORY_PAGE_SIZE + " per page)")));
        navigationPanel.add(nextButton);
        pagerPanel.add(navigationPanel, BorderLayout.CENTER);
        pagerPanel.setVisible(true);
        pagerPanel.revalidate();
        pagerPanel.repaint();
    }

    private static void hideHistoryPager() {
        if (historyPagerPanel != null) {
            historyPagerPanel.setVisible(false);
            historyPagerPanel.removeAll();
        }
    }

    private static void showRecordTable(JFrame frame, JScrollPane scrollPane,
                                        JPanel pagerPanel, int page) {
        Vector<String> columns = new Vector<>(Arrays.asList(
                text("记录号", "Record ID"),
                text("操作", "Action"),
                text("操作时间", "Time"),
                text("针号", "Needle ID"),
                text("针名", "Needle Name"),
                text("工号", "Employee ID"),
                text("姓名", "Name"),
                text("数量", "Quantity"),
                text("源库号", "Source ID"),
                text("源库名", "Source Warehouse"),
                text("目标库号", "Target ID"),
                text("目标库名", "Target Warehouse"),
                text("操作员", "Operator")));
        Vector<Vector<Object>> rows = new Vector<>();
        boolean hasNextPage = false;
        boolean querySucceeded = false;

        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT o.记录号, o.操作, o.操作时间, o.针号, n.针名, "
                             + "o.工号, e.姓名, o.数量, o.源库号, sw.库名 AS 源库名, "
                             + "o.目标库号, tw.库名 AS 目标库名, o.操作员 "
                             + "FROM 操作记录表 o "
                             + "LEFT JOIN 针表 n ON n.针号 = o.针号 "
                             + "LEFT JOIN 员工表 e ON e.工号 = o.工号 "
                             + "LEFT JOIN 仓库表 sw ON sw.库号 = o.源库号 "
                             + "LEFT JOIN 仓库表 tw ON tw.库号 = o.目标库号 "
                             + "ORDER BY o.记录号 DESC LIMIT ? OFFSET ?")) {
            statement.setInt(1, HISTORY_PAGE_SIZE + 1);
            statement.setInt(2, page * HISTORY_PAGE_SIZE);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    if (rows.size() == HISTORY_PAGE_SIZE) {
                        hasNextPage = true;
                        break;
                    }
                    Vector<Object> row = new Vector<>();
                    row.add(result.getInt("记录号"));
                    row.add(result.getString("操作"));
                    row.add(result.getString("操作时间"));
                    row.add(result.getString("针号"));
                    row.add(result.getString("针名"));
                    row.add(result.getString("工号"));
                    row.add(result.getString("姓名"));
                    row.add(result.getInt("数量"));
                    row.add(result.getString("源库号"));
                    row.add(result.getString("源库名"));
                    row.add(result.getString("目标库号"));
                    row.add(result.getString("目标库名"));
                    row.add(result.getString("操作员"));
                    rows.add(row);
                }
            }
            querySucceeded = true;
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(scrollPane,
                    "无法读取操作记录：" + exception.getMessage(),
                    "读取失败", JOptionPane.ERROR_MESSAGE);
        }
        if (querySucceeded && rows.isEmpty() && page > 0) {
            showRecordTable(frame, scrollPane, pagerPanel, page - 1);
            return;
        }

        JTable table = new JTable(new DefaultTableModel(rows, columns) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        });
        table.setFillsViewportHeight(true);
        table.setRowHeight(24);
        table.getTableHeader().setReorderingAllowed(false);
        table.setAutoCreateRowSorter(true);

        JPopupMenu popupMenu = new JPopupMenu();
        JMenuItem modifyItem = new JMenuItem(text("修改记录", "Modify Record"));
        JMenuItem deleteItem = new JMenuItem(text("删除记录", "Delete Record"));
        JMenuItem exportItem = new JMenuItem(text("导出记录 CSV", "Export Records CSV"));
        boolean isAdmin = isAdminAccount(currentOperator);
        modifyItem.setEnabled(isAdmin);
        deleteItem.setEnabled(isAdmin);
        popupMenu.add(modifyItem);
        popupMenu.add(deleteItem);
        popupMenu.add(exportItem);

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                if (event.isPopupTrigger()) {
                    showPopup(event);
                }
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                if (event.isPopupTrigger()) {
                    showPopup(event);
                }
            }

            private void showPopup(MouseEvent event) {
                int viewRow = table.rowAtPoint(event.getPoint());
                if (viewRow >= 0) {
                    table.setRowSelectionInterval(viewRow, viewRow);
                }
                modifyItem.setEnabled(isAdmin && viewRow >= 0);
                deleteItem.setEnabled(isAdmin && viewRow >= 0);
                exportItem.setEnabled(true);
                popupMenu.show(table, event.getX(), event.getY());
            }
        });

        modifyItem.addActionListener(event -> {
            int viewRow = table.getSelectedRow();
            if (viewRow < 0) {
                return;
            }
            int modelRow = table.convertRowIndexToModel(viewRow);
            int recordId = Integer.parseInt(
                    table.getModel().getValueAt(modelRow, 0).toString());
            showModifyRecordDialog(frame, recordId);
            showRecordTable(frame, scrollPane, pagerPanel, page);
        });

        deleteItem.addActionListener(event -> {
            int viewRow = table.getSelectedRow();
            if (viewRow < 0) {
                return;
            }
            int modelRow = table.convertRowIndexToModel(viewRow);
            int recordId = Integer.parseInt(
                    table.getModel().getValueAt(modelRow, 0).toString());
            deleteMovementRecord(frame, recordId);
            showRecordTable(frame, scrollPane, pagerPanel, page);
        });
        exportItem.addActionListener(event -> exportRecordCsv(frame));

        scrollPane.setViewportView(table);
        scrollPane.setBorder(javax.swing.BorderFactory.createTitledBorder(
                text("全部操作记录（右键修改、删除或导出）",
                        "All Operation Records (right-click to modify, delete, or export)")));
        showHistoryPager(pagerPanel, page, page > 0, hasNextPage,
                () -> showRecordTable(frame, scrollPane, pagerPanel, page - 1),
                () -> showRecordTable(frame, scrollPane, pagerPanel, page + 1));
    }

    private static void showModifyRecordDialog(JFrame frame, int recordId) {
        String action = "";
        String time = "";
        String needleCode = "";
        String employeeCode = "";
        int quantity = 1;
        String operator = "";

        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT 操作, 操作时间, 针号, 工号, 数量, 操作员 "
                             + "FROM 操作记录表 WHERE 记录号 = ?")) {
            statement.setInt(1, recordId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) {
                    return;
                }
                action = result.getString("操作");
                time = result.getString("操作时间");
                needleCode = result.getString("针号");
                employeeCode = result.getString("工号");
                quantity = result.getInt("数量");
                operator = result.getString("操作员");
            }
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(frame,
                    text("无法读取记录：" + exception.getMessage(),
                            "Unable to read record: " + exception.getMessage()),
                    text("修改失败", "Modify Failed"),
                    JOptionPane.ERROR_MESSAGE);
            return;
        }

        JPanel panel = new JPanel(new GridLayout(6, 2, 6, 6));
        JTextField actionField = new JTextField(action);
        JTextField timeField = new JTextField(time);
        JTextField needleField = new JTextField(needleCode);
        JTextField employeeField = new JTextField(employeeCode == null ? "" : employeeCode);
        JTextField quantityField = new JTextField(Integer.toString(quantity));
        JTextField operatorField = new JTextField(operator);
        panel.add(new JLabel(text("操作（补仓入库/换针/报废）：",
                "Action (Restock/Exchange/Scrap):")));
        panel.add(actionField);
        panel.add(new JLabel(text("操作时间：", "Time:")));
        panel.add(timeField);
        panel.add(new JLabel(text("针号：", "Needle ID:")));
        panel.add(needleField);
        panel.add(new JLabel(text("工号：", "Employee ID:")));
        panel.add(employeeField);
        panel.add(new JLabel(text("数量：", "Quantity:")));
        panel.add(quantityField);
        panel.add(new JLabel(text("操作员：", "Operator:")));
        panel.add(operatorField);

        int choice = JOptionPane.showConfirmDialog(frame, panel,
                text("修改记录 #" + recordId, "Modify Record #" + recordId),
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) {
            return;
        }

        String newAction = actionField.getText().trim();
        String newTime = timeField.getText().trim();
        String newNeedle = needleField.getText().trim();
        String newEmployee = employeeField.getText().trim();
        String newOperator = operatorField.getText().trim();
        int newQuantity;
        try {
            newQuantity = Integer.parseInt(quantityField.getText().trim());
            if (newQuantity <= 0) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException exception) {
            JOptionPane.showMessageDialog(frame,
                    text("数量必须是大于 0 的整数。",
                            "Quantity must be an integer greater than 0."),
                    text("修改失败", "Modify Failed"),
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (!"补仓入库".equals(newAction)
                && !"换针".equals(newAction)
                && !"报废".equals(newAction)) {
            JOptionPane.showMessageDialog(frame,
                    text("操作只能是：补仓入库、换针或报废。",
                            "Action must be Restock, Exchange, or Scrap."),
                    text("修改失败", "Modify Failed"),
                    JOptionPane.WARNING_MESSAGE);
            return;
        }
        if ("换针".equals(newAction) && newEmployee.isEmpty()) {
            JOptionPane.showMessageDialog(frame,
                    text("换针记录必须填写工号。",
                            "Exchange records require an employee ID."),
                    text("修改失败", "Modify Failed"),
                    JOptionPane.WARNING_MESSAGE);
            return;
        }

        String sourceWarehouse = null;
        String targetWarehouse = null;
        if ("补仓入库".equals(newAction)) {
            targetWarehouse = "G";
        } else if ("换针".equals(newAction)) {
            sourceWarehouse = "G";
            targetWarehouse = "B";
        } else {
            sourceWarehouse = "B";
            targetWarehouse = "S";
        }

        try (Connection connection = DriverManager.getConnection(DATABASE_URL)) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE 操作记录表 SET 操作 = ?, 操作时间 = ?, 针号 = ?, "
                                + "工号 = ?, 数量 = ?, 源库号 = ?, 目标库号 = ?, "
                                + "操作员 = ? WHERE 记录号 = ?")) {
                    statement.setString(1, newAction);
                    statement.setString(2, newTime);
                    statement.setString(3, newNeedle);
                    statement.setString(4, newEmployee.isEmpty() ? null : newEmployee);
                    statement.setInt(5, newQuantity);
                    statement.setString(6, sourceWarehouse);
                    statement.setString(7, targetWarehouse);
                    statement.setString(8, newOperator);
                    statement.setInt(9, recordId);
                    statement.executeUpdate();
                }
                rebuildInventory(connection);
                connection.commit();
                JOptionPane.showMessageDialog(frame,
                        text("记录已修改，库存已重新核算。",
                                "Record modified; inventory recalculated."),
                        text("修改成功", "Modified Successfully"),
                        JOptionPane.INFORMATION_MESSAGE);
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(frame,
                    text("修改记录失败：" + exception.getMessage(),
                            "Failed to modify record: " + exception.getMessage()),
                    text("修改失败", "Modify Failed"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void deleteMovementRecord(JFrame frame, int recordId) {
        int choice = JOptionPane.showConfirmDialog(frame,
                text("确定删除记录 #" + recordId + " 吗？库存会同步重新核算。",
                        "Delete record #" + recordId + "? Inventory will be recalculated."),
                text("删除操作记录", "Delete Operation Record"),
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.YES_OPTION) {
            return;
        }

        try (Connection connection = DriverManager.getConnection(DATABASE_URL)) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement statement = connection.prepareStatement(
                        "DELETE FROM 操作记录表 WHERE 记录号 = ?")) {
                    statement.setInt(1, recordId);
                    statement.executeUpdate();
                }
                rebuildInventory(connection);
                connection.commit();
                JOptionPane.showMessageDialog(frame,
                        text("记录已删除，库存已同步。",
                                "Record deleted; inventory synchronized."),
                        text("删除成功", "Deleted Successfully"),
                        JOptionPane.INFORMATION_MESSAGE);
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(frame,
                    text("删除记录失败：" + exception.getMessage(),
                            "Failed to delete record: " + exception.getMessage()),
                    text("删除失败", "Delete Failed"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void rebuildInventory(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.executeUpdate("DELETE FROM 库存表");
        }

        try (PreparedStatement insert = connection.prepareStatement(
                     "INSERT OR REPLACE INTO 库存表 (针号, 库号, 数量) VALUES (?, ?, ?)")) {
            try (Statement statement = connection.createStatement();
                 ResultSet needles = statement.executeQuery(
                         "SELECT 针号 FROM 针表 "
                                 + "UNION SELECT 针号 FROM 操作记录表")) {
                while (needles.next()) {
                    String needleCode = needles.getString("针号");
                    int replenishQty = sumMovement(
                            connection, "补仓入库", needleCode);
                    int exchangeQty = sumMovement(
                            connection, "换针", needleCode);
                    int scrapQty = sumMovement(
                            connection, "报废", needleCode);

                    int goodQty = replenishQty - exchangeQty;
                    int badQty = exchangeQty - scrapQty;
                    int scrapStock = scrapQty;
                    if (goodQty < 0) {
                        throw new SQLException(
                                "针号 " + needleCode + " 的好针仓库存不能为负数");
                    }
                    if (badQty < 0) {
                        throw new SQLException(
                                "针号 " + needleCode + " 的坏针仓库存不能为负数");
                    }

                    insertWarehouseStock(insert, needleCode, "G", goodQty);
                    insertWarehouseStock(insert, needleCode, "B", badQty);
                    insertWarehouseStock(insert, needleCode, "S", scrapStock);
                }
            }
        }
    }

    private static int sumMovement(Connection connection,
                                   String action,
                                   String needleCode) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COALESCE(SUM(数量), 0) AS 总数 "
                        + "FROM 操作记录表 WHERE 操作 = ? AND 针号 = ?")) {
            statement.setString(1, action);
            statement.setString(2, needleCode);
            try (ResultSet result = statement.executeQuery()) {
                return result.getInt("总数");
            }
        }
    }

    private static void insertWarehouseStock(PreparedStatement insert,
                                             String needleCode,
                                             String warehouseCode,
                                             int quantity) throws SQLException {
        insert.setString(1, needleCode);
        insert.setString(2, warehouseCode);
        insert.setInt(3, quantity);
        insert.executeUpdate();
    }

    private static void importInventoryCsv(JScrollPane scrollPane) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("导入库存报表 CSV");
        if (chooser.showOpenDialog(scrollPane) != JFileChooser.APPROVE_OPTION) {
            return;
        }

        File file = chooser.getSelectedFile();
        int importedCount = 0;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(
                        new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            boolean firstLine = true;
            try (Connection connection = DriverManager.getConnection(DATABASE_URL)) {
                connection.setAutoCommit(false);
                try (PreparedStatement upsertNeedle = connection.prepareStatement(
                             "INSERT OR REPLACE INTO 针表 (针号, 针名) VALUES (?, ?)");
                     PreparedStatement upsertStock = connection.prepareStatement(
                             "INSERT OR REPLACE INTO 库存表 (针号, 库号, 数量) VALUES (?, ?, ?)")) {
                    while ((line = reader.readLine()) != null) {
                        line = line.trim();
                        if (line.isEmpty()) {
                            continue;
                        }
                        if (line.charAt(0) == '\ufeff') {
                            line = line.substring(1);
                        }
                        String[] values = line.split(",", -1);
                        if (values.length < 4) {
                            continue;
                        }
                        if (firstLine
                                && "针号".equals(values[0].trim())
                                && (values.length == 4
                                || "针名".equals(values[1].trim()))) {
                            firstLine = false;
                            continue;
                        }
                        firstLine = false;

                        String needleCode;
                        String needleName;
                        int good;
                        int bad;
                        int scrap;
                        if (values.length >= 5) {
                            needleCode = values[0].trim();
                            needleName = values[1].trim();
                            good = Integer.parseInt(values[2].trim());
                            bad = Integer.parseInt(values[3].trim());
                            scrap = Integer.parseInt(values[4].trim());
                        } else {
                            needleCode = values[0].trim();
                            needleName = needleCode;
                            good = Integer.parseInt(values[1].trim());
                            bad = Integer.parseInt(values[2].trim());
                            scrap = Integer.parseInt(values[3].trim());
                        }
                        if (needleCode.isEmpty()
                                || good < 0 || bad < 0 || scrap < 0) {
                            throw new NumberFormatException();
                        }
                        upsertNeedle.setString(1, needleCode);
                        upsertNeedle.setString(2, needleName.isEmpty()
                                ? needleCode : needleName);
                        upsertNeedle.executeUpdate();
                        int beforeGood = getStock(connection, needleCode, "G");
                        int beforeBad = getStock(connection, needleCode, "B");
                        int beforeScrap = getStock(connection, needleCode, "S");
                        setStockRow(upsertStock, needleCode, "G", good);
                        setStockRow(upsertStock, needleCode, "B", bad);
                        setStockRow(upsertStock, needleCode, "S", scrap);
                        recordInventoryAudit(connection, "导入库存", needleCode,
                                null, "G", good, beforeGood, good);
                        recordInventoryAudit(connection, "导入库存", needleCode,
                                null, "B", bad, beforeBad, bad);
                        recordInventoryAudit(connection, "导入库存", needleCode,
                                null, "S", scrap, beforeScrap, scrap);
                        importedCount++;
                    }
                    connection.commit();
                } catch (NumberFormatException | SQLException exception) {
                    connection.rollback();
                    throw exception;
                } finally {
                    connection.setAutoCommit(true);
                }
            }
            JOptionPane.showMessageDialog(scrollPane,
                    "已导入 " + importedCount + " 条库存记录。",
                    "导入完成", JOptionPane.INFORMATION_MESSAGE);
        } catch (NumberFormatException exception) {
            JOptionPane.showMessageDialog(scrollPane,
                    "库存CSV格式错误：针号不能为空，数量必须是大于等于0的整数。",
                    "导入失败", JOptionPane.ERROR_MESSAGE);
        } catch (SQLException | IOException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(scrollPane,
                    "导入库存失败：" + exception.getMessage(),
                    "导入失败", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void exportCsv(Connection connection,
                                  String filePath,
                                  String sql,
                                  String[] columnNames) throws SQLException, IOException {
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery();
             BufferedWriter writer = new BufferedWriter(
                     new OutputStreamWriter(
                             new FileOutputStream(filePath),
                             StandardCharsets.UTF_8))) {
            writer.write('\ufeff');
            for (int index = 0; index < columnNames.length; index++) {
                if (index > 0) {
                    writer.write(",");
                }
                writer.write(escapeCsv(columnNames[index]));
            }
            writer.newLine();
            while (result.next()) {
                for (int index = 0; index < columnNames.length; index++) {
                    if (index > 0) {
                        writer.write(",");
                    }
                    writer.write(escapeCsv(
                            result.getString(index + 1)));
                }
                writer.newLine();
            }
        }
    }

    private static String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        if (value.indexOf(',') >= 0
                || value.indexOf('"') >= 0
                || value.indexOf('\n') >= 0
                || value.indexOf('\r') >= 0) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private static void exportRecordCsv(java.awt.Component owner) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("导出操作记录 CSV");
        chooser.setSelectedFile(new File("操作记录_" + LocalDate.now() + ".csv"));
        if (chooser.showSaveDialog(owner) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = ensureCsvExtension(chooser.getSelectedFile());
        String sql = "SELECT o.记录号, o.操作, o.操作时间, o.针号, n.针名, "
                + "o.工号, e.姓名, o.数量, o.源库号, sw.库名, "
                + "o.目标库号, tw.库名, o.操作员 "
                + "FROM 操作记录表 o "
                + "LEFT JOIN 针表 n ON n.针号 = o.针号 "
                + "LEFT JOIN 员工表 e ON e.工号 = o.工号 "
                + "LEFT JOIN 仓库表 sw ON sw.库号 = o.源库号 "
                + "LEFT JOIN 仓库表 tw ON tw.库号 = o.目标库号 "
                + "ORDER BY o.记录号 DESC";
        try (Connection connection = DriverManager.getConnection(DATABASE_URL)) {
            exportCsv(connection, file.getAbsolutePath(), sql,
                    new String[]{"记录号", "操作", "操作时间", "针号", "针名", "工号",
                            "姓名", "数量", "源库号", "源库名", "目标库号", "目标库名", "操作员"});
            JOptionPane.showMessageDialog(owner,
                    "操作记录已导出：\n" + file.getAbsolutePath(),
                    "导出完成", JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException | IOException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(owner,
                    "导出操作记录失败：" + exception.getMessage(),
                    "导出失败", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void exportExchangeReportCsv(java.awt.Component owner,
                                                String period,
                                                LocalDate startDate,
                                                LocalDate endDate) {
        String title;
        String fileName;
        if ("week".equals(period)) {
            title = "导出本周换针记录 CSV";
            fileName = "本周换针记录_" + startDate + "_" + endDate + ".csv";
        } else if ("month".equals(period)) {
            title = "导出本月换针记录 CSV";
            fileName = "本月换针记录_" + startDate + "_" + endDate + ".csv";
        } else {
            title = "导出今日换针记录 CSV";
            fileName = "今日换针记录_" + startDate + ".csv";
        }

        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setSelectedFile(new File(fileName));
        if (chooser.showSaveDialog(owner) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = ensureCsvExtension(chooser.getSelectedFile());
        String sql = "SELECT o.记录号, o.操作时间, o.工号, e.姓名, "
                + "o.针号, n.针名, o.数量, o.操作员 "
                + "FROM 操作记录表 o "
                + "LEFT JOIN 员工表 e ON e.工号 = o.工号 "
                + "LEFT JOIN 针表 n ON n.针号 = o.针号 "
                + "WHERE o.操作 = '换针' "
                + "AND substr(o.操作时间, 1, 10) >= '" + startDate + "' "
                + "AND substr(o.操作时间, 1, 10) <= '" + endDate + "' "
                + "ORDER BY o.记录号 DESC";
        try (Connection connection = DriverManager.getConnection(DATABASE_URL)) {
            exportCsv(connection, file.getAbsolutePath(), sql,
                    new String[]{"记录号", "操作时间", "工号", "姓名",
                            "针号", "针名", "数量", "操作员"});
            JOptionPane.showMessageDialog(owner,
                    "换针记录已导出：\n" + file.getAbsolutePath(),
                    "导出完成", JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException | IOException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(owner,
                    "导出换针记录失败：" + exception.getMessage(),
                    "导出失败", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void exportInventoryAuditCsv(java.awt.Component owner) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("导出库存变动记录 CSV");
        chooser.setSelectedFile(new File("库存变动记录_" + LocalDate.now() + ".csv"));
        if (chooser.showSaveDialog(owner) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = ensureCsvExtension(chooser.getSelectedFile());
        String sql = "SELECT a.记录号, a.操作, a.操作时间, a.针号, n.针名, "
                + "a.数量, a.源库号, a.目标库号, a.操作员, a.变动前, a.变动后 "
                + "FROM 库存变动记录表 a "
                + "LEFT JOIN 针表 n ON n.针号 = a.针号 "
                + "ORDER BY a.记录号 DESC";
        try (Connection connection = DriverManager.getConnection(DATABASE_URL)) {
            exportCsv(connection, file.getAbsolutePath(), sql,
                    new String[]{"记录号", "操作", "操作时间", "针号", "针名",
                            "数量", "源库号", "目标库号", "操作员", "变动前", "变动后"});
            JOptionPane.showMessageDialog(owner,
                    "库存变动记录已导出：\n" + file.getAbsolutePath(),
                    "导出完成", JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException | IOException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(owner,
                    "导出库存变动记录失败：" + exception.getMessage(),
                    "导出失败", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static File ensureCsvExtension(File file) {
        String path = file.getAbsolutePath();
        if (!path.toLowerCase().endsWith(".csv")) {
            return new File(path + ".csv");
        }
        return file;
    }

    private static String[] parseCsvLine(String line) {
        java.util.List<String> values = new java.util.ArrayList<>();
        StringBuilder value = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < line.length(); index++) {
            char character = line.charAt(index);
            if (character == '"') {
                if (quoted && index + 1 < line.length()
                        && line.charAt(index + 1) == '"') {
                    value.append('"');
                    index++;
                } else {
                    quoted = !quoted;
                }
            } else if (character == ',' && !quoted) {
                values.add(value.toString().trim());
                value.setLength(0);
            } else {
                value.append(character);
            }
        }
        values.add(value.toString().trim());
        return values.toArray(new String[0]);
    }

    private static void exportYearEndFiles(JFrame frame) {
        int year = LocalDate.now().getYear();
        String directory = System.getProperty("user.dir");
        String prefix = "结转_" + year + "_";
        try (Connection connection = DriverManager.getConnection(DATABASE_URL)) {
            exportCsv(connection,
                    new File(directory, prefix + "仓库资料.csv").getAbsolutePath(),
                    "SELECT 库号, 库名 FROM 仓库表 ORDER BY 库号",
                    new String[]{"库号", "库名"});
            exportCsv(connection,
                    new File(directory, prefix + "员工资料.csv").getAbsolutePath(),
                    "SELECT 工号, 姓名 FROM 员工表 ORDER BY 工号",
                    new String[]{"工号", "姓名"});
            exportCsv(connection,
                    new File(directory, prefix + "针资料.csv").getAbsolutePath(),
                    "SELECT 针号, 针名 FROM 针表 ORDER BY 针号",
                    new String[]{"针号", "针名"});
            exportCsv(connection,
                    new File(directory, prefix + "库存报表.csv").getAbsolutePath(),
                    "SELECT n.针号, n.针名, "
                            + "COALESCE((SELECT 数量 FROM 库存表 g "
                            + "WHERE g.针号=n.针号 AND g.库号='G'),0) AS 好针仓, "
                            + "COALESCE((SELECT 数量 FROM 库存表 b "
                            + "WHERE b.针号=n.针号 AND b.库号='B'),0) AS 坏针仓, "
                            + "COALESCE((SELECT 数量 FROM 库存表 s "
                            + "WHERE s.针号=n.针号 AND s.库号='S'),0) AS 报废仓 "
                            + "FROM 针表 n ORDER BY n.针号",
                    new String[]{"针号", "针名", "好针仓", "坏针仓", "报废仓"});
            exportCsv(connection,
                    new File(directory, prefix + "登录账号.csv").getAbsolutePath(),
                    "SELECT username, "
                            + "CASE WHEN role = 'admin' THEN '管理员' "
                            + "ELSE '普通换针员' END AS role "
                            + "FROM accounts ORDER BY username",
                    new String[]{"登录账号", "角色"});

            JOptionPane.showMessageDialog(frame,
                    "年度结转完成，已在程序目录导出：\n"
                            + prefix + "仓库资料.csv\n"
                            + prefix + "员工资料.csv\n"
                            + prefix + "针资料.csv\n"
                            + prefix + "库存报表.csv\n"
                            + prefix + "登录账号.csv",
                    "年度结转", JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException | IOException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(frame,
                    "年度结转失败：" + exception.getMessage(),
                    "年度结转", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void showInventoryTable(JScrollPane scrollPane) {
        hideHistoryPager();
        scrollPane.setBorder(null);
        Vector<String> columns = new Vector<>(Arrays.asList(
                text("针号", "Needle ID"),
                text("针名", "Needle Name"),
                text("好针仓", "Good Warehouse"),
                text("坏针仓", "Bad Warehouse"),
                text("报废仓", "Scrap Warehouse"),
                text("合计", "Total")));
        Vector<Vector<Object>> rows = new Vector<>();

        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT 针号, 针名 FROM 针表 ORDER BY 针号");
             ResultSet needleResult = statement.executeQuery()) {
            while (needleResult.next()) {
                String needleCode = needleResult.getString("针号");
                int goodStock = getStock(connection, needleCode, "G");
                int badStock = getStock(connection, needleCode, "B");
                int scrapStock = getStock(connection, needleCode, "S");
                Vector<Object> row = new Vector<>();
                row.add(needleCode);
                row.add(needleResult.getString("针名"));
                row.add(goodStock);
                row.add(badStock);
                row.add(scrapStock);
                row.add(goodStock + badStock + scrapStock);
                rows.add(row);
            }
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(scrollPane,
                    "无法读取库存：" + exception.getMessage(),
                    "读取失败", JOptionPane.ERROR_MESSAGE);
        }

        JTable table = new JTable(new DefaultTableModel(rows, columns) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        });
        table.setFillsViewportHeight(true);
        table.setRowHeight(24);
        table.getTableHeader().setReorderingAllowed(false);

        JPopupMenu popupMenu = new JPopupMenu();
        JMenuItem importInventoryItem = new JMenuItem(
                text("导入库存 CSV", "Import Inventory CSV"));
        JMenuItem modifyStockItem = new JMenuItem(
                text("修改库存", "Modify Stock"));
        JMenuItem deleteStockItem = new JMenuItem(
                text("删除针库存", "Delete Needle Stock"));
        JMenuItem auditItem = new JMenuItem(
                text("查看库存变动记录", "View Inventory Audit"));
        boolean isAdmin = isAdminAccount(currentOperator);
        importInventoryItem.setEnabled(isAdmin);
        modifyStockItem.setEnabled(isAdmin);
        deleteStockItem.setEnabled(isAdmin);
        auditItem.setEnabled(true);
        popupMenu.add(importInventoryItem);
        popupMenu.add(modifyStockItem);
        popupMenu.add(deleteStockItem);
        popupMenu.add(auditItem);
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                if (event.isPopupTrigger()) {
                    showPopup(event);
                }
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                if (event.isPopupTrigger()) {
                    showPopup(event);
                }
            }

            private void showPopup(MouseEvent event) {
                int viewRow = table.rowAtPoint(event.getPoint());
                if (viewRow >= 0) {
                    table.setRowSelectionInterval(viewRow, viewRow);
                }
                modifyStockItem.setEnabled(isAdmin && viewRow >= 0);
                deleteStockItem.setEnabled(isAdmin && viewRow >= 0);
                popupMenu.show(table, event.getX(), event.getY());
            }
        });

        importInventoryItem.addActionListener(event -> {
            importInventoryCsv(scrollPane);
            showInventoryTable(scrollPane);
        });
        modifyStockItem.addActionListener(event -> {
            int viewRow = table.getSelectedRow();
            if (viewRow < 0) {
                return;
            }
            int modelRow = table.convertRowIndexToModel(viewRow);
            String needleCode = table.getModel().getValueAt(modelRow, 0).toString();
            modifyInventoryStock(scrollPane, needleCode);
            showInventoryTable(scrollPane);
        });
        deleteStockItem.addActionListener(event -> {
            int viewRow = table.getSelectedRow();
            if (viewRow < 0) {
                return;
            }
            int modelRow = table.convertRowIndexToModel(viewRow);
            String needleCode = table.getModel().getValueAt(modelRow, 0).toString();
            deleteInventoryStock(scrollPane, needleCode);
            showInventoryTable(scrollPane);
        });
        auditItem.addActionListener(event -> showInventoryAuditTable(scrollPane));
        scrollPane.setViewportView(table);
    }

    private static void modifyInventoryStock(JScrollPane scrollPane, String needleCode) {
        JPanel panel = new JPanel(new GridLayout(3, 2, 6, 6));
        JTextField goodField = new JTextField();
        JTextField badField = new JTextField();
        JTextField scrapField = new JTextField();
        int[] before = new int[3];
        try (Connection connection = DriverManager.getConnection(DATABASE_URL)) {
            before[0] = getStock(connection, needleCode, "G");
            before[1] = getStock(connection, needleCode, "B");
            before[2] = getStock(connection, needleCode, "S");
            goodField.setText(Integer.toString(before[0]));
            badField.setText(Integer.toString(before[1]));
            scrapField.setText(Integer.toString(before[2]));
        } catch (SQLException exception) {
            exception.printStackTrace();
        }
        panel.add(new JLabel(text("好针仓：", "Good Warehouse:")));
        panel.add(goodField);
        panel.add(new JLabel(text("坏针仓：", "Bad Warehouse:")));
        panel.add(badField);
        panel.add(new JLabel(text("报废仓：", "Scrap Warehouse:")));
        panel.add(scrapField);

        int choice = JOptionPane.showConfirmDialog(scrollPane, panel,
                text("修改针库存：" + needleCode,
                        "Modify Needle Stock: " + needleCode),
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) {
            return;
        }
        try {
            int good = Integer.parseInt(goodField.getText().trim());
            int bad = Integer.parseInt(badField.getText().trim());
            int scrap = Integer.parseInt(scrapField.getText().trim());
            if (good < 0 || bad < 0 || scrap < 0) {
                throw new NumberFormatException();
            }
            try (Connection connection = DriverManager.getConnection(DATABASE_URL)) {
                connection.setAutoCommit(false);
                try {
                    try (PreparedStatement statement = connection.prepareStatement(
                            "INSERT OR REPLACE INTO 库存表 (针号, 库号, 数量) "
                                    + "VALUES (?, ?, ?)")) {
                        setStockRow(statement, needleCode, "G", good);
                        setStockRow(statement, needleCode, "B", bad);
                        setStockRow(statement, needleCode, "S", scrap);
                    }
                    int[] after = {good, bad, scrap};
                    String[] warehouseCodes = {"G", "B", "S"};
                    for (int i = 0; i < warehouseCodes.length; i++) {
                        if (before[i] != after[i]) {
                            recordInventoryAudit(connection, "修改库存", needleCode,
                                    warehouseCodes[i], warehouseCodes[i], after[i],
                                    before[i], after[i]);
                        }
                    }
                    connection.commit();
                } catch (SQLException exception) {
                    connection.rollback();
                    throw exception;
                } finally {
                    connection.setAutoCommit(true);
                }
                JOptionPane.showMessageDialog(scrollPane,
                        text("针库存已修改。", "Needle stock has been modified."),
                        text("修改成功", "Modified Successfully"),
                        JOptionPane.INFORMATION_MESSAGE);
            } catch (SQLException exception) {
                throw exception;
            }
        } catch (NumberFormatException exception) {
            JOptionPane.showMessageDialog(scrollPane,
                    text("库存数量必须是大于等于 0 的整数。",
                            "Stock quantity must be an integer greater than or equal to 0."),
                    text("修改失败", "Modify Failed"),
                    JOptionPane.WARNING_MESSAGE);
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(scrollPane,
                    text("修改库存失败：" + exception.getMessage(),
                            "Failed to modify stock: " + exception.getMessage()),
                    text("修改失败", "Modify Failed"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void setStockRow(PreparedStatement statement,
                                    String needleCode,
                                    String warehouseCode,
                                    int quantity) throws SQLException {
        statement.setString(1, needleCode);
        statement.setString(2, warehouseCode);
        statement.setInt(3, quantity);
        statement.executeUpdate();
    }

    private static void showInventoryAuditTable(JScrollPane scrollPane) {
        hideHistoryPager();
        Vector<String> columns = new Vector<>(Arrays.asList(
                text("记录号", "Record ID"),
                text("操作", "Action"),
                text("操作时间", "Time"),
                text("针号", "Needle ID"),
                text("针名", "Needle Name"),
                text("数量", "Quantity"),
                text("源库号", "Source ID"),
                text("目标库号", "Target ID"),
                text("操作员", "Operator"),
                text("变动前", "Before"),
                text("变动后", "After")));
        Vector<Vector<Object>> rows = new Vector<>();
        String sql = "SELECT a.记录号, a.操作, a.操作时间, a.针号, n.针名, "
                + "a.数量, a.源库号, a.目标库号, a.操作员, a.变动前, a.变动后 "
                + "FROM 库存变动记录表 a "
                + "LEFT JOIN 针表 n ON n.针号 = a.针号 "
                + "ORDER BY a.记录号 DESC";
        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            while (result.next()) {
                Vector<Object> row = new Vector<>();
                row.add(result.getInt("记录号"));
                row.add(result.getString("操作"));
                row.add(result.getString("操作时间"));
                row.add(result.getString("针号"));
                row.add(result.getString("针名"));
                row.add(result.getInt("数量"));
                row.add(result.getString("源库号"));
                row.add(result.getString("目标库号"));
                row.add(result.getString("操作员"));
                row.add(result.getInt("变动前"));
                row.add(result.getInt("变动后"));
                rows.add(row);
            }
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(scrollPane,
                    "无法读取库存变动记录：" + exception.getMessage(),
                    "读取失败", JOptionPane.ERROR_MESSAGE);
        }

        JTable table = new JTable(new DefaultTableModel(rows, columns) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        });
        table.setFillsViewportHeight(true);
        table.setRowHeight(24);
        table.getTableHeader().setReorderingAllowed(false);
        table.setAutoCreateRowSorter(true);
        JPopupMenu popupMenu = new JPopupMenu();
        JMenuItem exportItem = new JMenuItem(
                text("导出库存变动记录 CSV", "Export Inventory Audit CSV"));
        popupMenu.add(exportItem);
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                if (event.isPopupTrigger()) {
                    popupMenu.show(table, event.getX(), event.getY());
                }
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                if (event.isPopupTrigger()) {
                    popupMenu.show(table, event.getX(), event.getY());
                }
            }
        });
        exportItem.addActionListener(event -> exportInventoryAuditCsv(scrollPane));
        scrollPane.setViewportView(table);
        scrollPane.setBorder(javax.swing.BorderFactory.createTitledBorder(
                text("库存变动记录（修改、删除针库存、导入库存）",
                        "Inventory Audit (modify, delete, or import)")));
    }

    private static void deleteInventoryStock(JScrollPane scrollPane, String needleCode) {
        int choice = JOptionPane.showConfirmDialog(scrollPane,
                text("确定删除针 " + needleCode + " 的库存吗？",
                        "Delete stock for needle " + needleCode + "?"),
                text("删除库存", "Delete Stock"),
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.YES_OPTION) {
            return;
        }
        try (Connection connection = DriverManager.getConnection(DATABASE_URL)) {
            connection.setAutoCommit(false);
            try {
                String[] warehouseCodes = {"G", "B", "S"};
                for (String warehouseCode : warehouseCodes) {
                    int before = getStock(connection, needleCode, warehouseCode);
                    recordInventoryAudit(connection, "删除针库存", needleCode,
                            warehouseCode, null, before, before, 0);
                }
                try (PreparedStatement statement = connection.prepareStatement(
                        "DELETE FROM 库存表 WHERE 针号 = ?")) {
                    statement.setString(1, needleCode);
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(true);
            }
            JOptionPane.showMessageDialog(scrollPane,
                    text("针库存已删除。", "Needle stock has been deleted."),
                    text("删除成功", "Deleted Successfully"),
                    JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(scrollPane,
                    text("删除库存失败：" + exception.getMessage(),
                            "Failed to delete stock: " + exception.getMessage()),
                    text("删除失败", "Delete Failed"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void showSettlementTable(JFrame frame, JScrollPane scrollPane,
                                            JPanel pagerPanel, int page) {
        scrollPane.setBorder(null);
        Vector<String> columns = new Vector<>(Arrays.asList(
                text("结算号", "Settlement ID"),
                text("结算时间", "Settlement Time"),
                text("针号", "Needle ID"),
                text("好针出库", "Good Issued"),
                text("坏针入库", "Bad Received"),
                text("坏针出库", "Bad Issued"),
                text("报废入库", "Scrap Received"),
                text("状态", "Status"),
                text("操作员", "Operator")));
        Vector<Vector<Object>> rows = new Vector<>();
        boolean hasNextPage = false;
        boolean querySucceeded = false;

        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT 结算号, 结算时间, 针号, 好针出库, 坏针入库, 坏针出库, "
                             + "报废入库, 是否结平, 操作员 "
                             + "FROM 结算表 ORDER BY 结算号 DESC LIMIT ? OFFSET ?")) {
            statement.setInt(1, HISTORY_PAGE_SIZE + 1);
            statement.setInt(2, page * HISTORY_PAGE_SIZE);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    if (rows.size() == HISTORY_PAGE_SIZE) {
                        hasNextPage = true;
                        break;
                    }
                    Vector<Object> row = new Vector<>();
                    row.add(result.getInt("结算号"));
                    row.add(result.getString("结算时间"));
                    row.add(result.getString("针号"));
                    row.add(result.getInt("好针出库"));
                    row.add(result.getInt("坏针入库"));
                    row.add(result.getInt("坏针出库"));
                    row.add(result.getInt("报废入库"));
                    row.add(result.getString("是否结平"));
                    row.add(result.getString("操作员"));
                    rows.add(row);
                }
            }
            querySucceeded = true;
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(scrollPane,
                    "无法读取结算记录：" + exception.getMessage(),
                    "读取失败", JOptionPane.ERROR_MESSAGE);
        }
        if (querySucceeded && rows.isEmpty() && page > 0) {
            showSettlementTable(frame, scrollPane, pagerPanel, page - 1);
            return;
        }

        JTable table = new JTable(new DefaultTableModel(rows, columns) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        });
        table.setFillsViewportHeight(true);
        table.setRowHeight(24);
        table.getTableHeader().setReorderingAllowed(false);
        JPopupMenu popupMenu = new JPopupMenu();
        JMenuItem deleteItem = new JMenuItem(
                text("删除结算记录", "Delete Settlement Record"));
        deleteItem.setEnabled(isAdminAccount(currentOperator));
        popupMenu.add(deleteItem);
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                if (event.isPopupTrigger()) {
                    showPopup(event);
                }
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                if (event.isPopupTrigger()) {
                    showPopup(event);
                }
            }

            private void showPopup(MouseEvent event) {
                int viewRow = table.rowAtPoint(event.getPoint());
                if (viewRow >= 0) {
                    table.setRowSelectionInterval(viewRow, viewRow);
                    popupMenu.show(table, event.getX(), event.getY());
                }
            }
        });
        deleteItem.addActionListener(event -> {
            int viewRow = table.getSelectedRow();
            if (viewRow < 0) {
                return;
            }
            int modelRow = table.convertRowIndexToModel(viewRow);
            int settlementId = Integer.parseInt(
                    table.getModel().getValueAt(modelRow, 0).toString());
            String needleCode = table.getModel().getValueAt(modelRow, 2).toString();
            int choice = JOptionPane.showConfirmDialog(frame,
                    text("确定删除针号 " + needleCode + " 的结算记录 #"
                                    + settlementId + " 吗？",
                            "Delete settlement record #" + settlementId
                                    + " for needle " + needleCode + "?"),
                    text("删除结算记录", "Delete Settlement Record"),
                    JOptionPane.YES_NO_OPTION,
                    JOptionPane.WARNING_MESSAGE);
            if (choice != JOptionPane.YES_OPTION) {
                return;
            }
            try (Connection connection = DriverManager.getConnection(DATABASE_URL);
                 PreparedStatement statement = connection.prepareStatement(
                         "DELETE FROM 结算表 WHERE 结算号 = ?")) {
                statement.setInt(1, settlementId);
                statement.executeUpdate();
                JOptionPane.showMessageDialog(frame,
                        text("结算记录已删除。", "Settlement record deleted."),
                        text("删除成功", "Deleted Successfully"),
                        JOptionPane.INFORMATION_MESSAGE);
                showSettlementTable(frame, scrollPane, pagerPanel, page);
            } catch (SQLException exception) {
                exception.printStackTrace();
                JOptionPane.showMessageDialog(frame,
                        text("删除结算记录失败：" + exception.getMessage(),
                                "Failed to delete settlement record: " + exception.getMessage()),
                        text("删除失败", "Delete Failed"),
                        JOptionPane.ERROR_MESSAGE);
            }
        });
        scrollPane.setViewportView(table);
        showHistoryPager(pagerPanel, page, page > 0, hasNextPage,
                () -> showSettlementTable(frame, scrollPane, pagerPanel, page - 1),
                () -> showSettlementTable(frame, scrollPane, pagerPanel, page + 1));
    }

    private static void showBusinessTable(JScrollPane scrollPane,
                                          String[] activeTable) {
        scrollPane.setBorder(null);
        String tableName = activeTable[0];
        String[] columnNames = {activeTable[1], activeTable[2]};
        Vector<String> columns = new Vector<>(Arrays.asList(
                masterCodeLabel(columnNames[0]),
                masterNameLabel(columnNames[1])));
        Vector<Vector<Object>> rows = new Vector<>();

        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(
                     "SELECT " + quoteColumns(columnNames)
                             + " FROM " + quoteIdentifier(tableName))) {
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    Vector<Object> row = new Vector<>();
                    for (String columnName : columnNames) {
                        row.add(result.getObject(columnName));
                    }
                    rows.add(row);
                }
            }
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(scrollPane,
                    text("无法读取" + masterTableName(tableName) + "：" + exception.getMessage(),
                            "Unable to read " + masterTableName(tableName) + ": "
                                    + exception.getMessage()),
                    text("读取失败", "Read Failed"),
                    JOptionPane.ERROR_MESSAGE);
        }

        DefaultTableModel model = new DefaultTableModel(rows, columns) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        JTable table = new JTable(model);
        table.setFillsViewportHeight(true);
        table.setRowHeight(24);
        table.getTableHeader().setReorderingAllowed(false);

        JPopupMenu popupMenu = new JPopupMenu();
        JMenuItem modifyItem = new JMenuItem(text("修改资料", "Modify Data"));
        JMenuItem deleteItem = new JMenuItem(text("删除资料", "Delete Data"));
        boolean isAdmin = isAdminAccount(currentOperator);
        modifyItem.setEnabled(isAdmin);
        deleteItem.setEnabled(isAdmin);
        popupMenu.add(modifyItem);
        popupMenu.add(deleteItem);
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent event) {
                if (event.isPopupTrigger()) {
                    showPopup(event);
                }
            }

            @Override
            public void mouseReleased(MouseEvent event) {
                if (event.isPopupTrigger()) {
                    showPopup(event);
                }
            }

            private void showPopup(MouseEvent event) {
                int viewRow = table.rowAtPoint(event.getPoint());
                if (viewRow >= 0) {
                    table.setRowSelectionInterval(viewRow, viewRow);
                    popupMenu.show(table, event.getX(), event.getY());
                }
            }
        });

        modifyItem.addActionListener(event -> {
            int viewRow = table.getSelectedRow();
            if (viewRow < 0) {
                return;
            }
            int modelRow = table.convertRowIndexToModel(viewRow);
            String oldCode = model.getValueAt(modelRow, 0).toString();
            String oldName = model.getValueAt(modelRow, 1) == null
                    ? "" : model.getValueAt(modelRow, 1).toString();
            modifyMasterRecord(scrollPane, tableName, columnNames[0],
                    columnNames[1], oldCode, oldName);
            showBusinessTable(scrollPane,
                    new String[]{tableName, columnNames[0], columnNames[1]});
        });
        deleteItem.addActionListener(event -> {
            int viewRow = table.getSelectedRow();
            if (viewRow < 0) {
                return;
            }
            int modelRow = table.convertRowIndexToModel(viewRow);
            String code = model.getValueAt(modelRow, 0).toString();
            deleteMasterRecord(scrollPane, tableName, columnNames[0], code);
            showBusinessTable(scrollPane,
                    new String[]{tableName, columnNames[0], columnNames[1]});
        });
        scrollPane.setViewportView(table);
    }

    private static void modifyMasterRecord(JScrollPane scrollPane,
                                           String tableName,
                                           String codeColumn,
                                           String nameColumn,
                                           String oldCode,
                                           String oldName) {
        JPanel panel = new JPanel(new GridLayout(2, 2, 6, 6));
        JTextField codeField = new JTextField(oldCode);
        JTextField nameField = new JTextField(oldName);
        panel.add(new JLabel(masterCodeLabel(codeColumn)
                + (englishLanguage ? ":" : "：")));
        panel.add(codeField);
        panel.add(new JLabel(masterNameLabel(nameColumn)
                + (englishLanguage ? ":" : "：")));
        panel.add(nameField);

        int choice = JOptionPane.showConfirmDialog(scrollPane, panel,
                text("修改基础资料", "Modify Master Data"),
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.PLAIN_MESSAGE);
        if (choice != JOptionPane.OK_OPTION) {
            return;
        }
        String newCode = codeField.getText().trim();
        String newName = nameField.getText().trim();
        if (newCode.isEmpty()) {
            JOptionPane.showMessageDialog(scrollPane,
                    text(masterCodeLabel(codeColumn) + "不能为空。",
                            masterCodeLabel(codeColumn) + " cannot be empty."),
                    text("修改失败", "Modify Failed"),
                    JOptionPane.WARNING_MESSAGE);
            return;
        }

        try (Connection connection = DriverManager.getConnection(DATABASE_URL)) {
            connection.setAutoCommit(false);
            try (PreparedStatement updateMaster = connection.prepareStatement(
                    "UPDATE " + quoteIdentifier(tableName)
                            + " SET " + quoteIdentifier(codeColumn) + " = ?, "
                            + quoteIdentifier(nameColumn) + " = ? "
                            + "WHERE " + quoteIdentifier(codeColumn) + " = ?")) {
                updateMaster.setString(1, newCode);
                updateMaster.setString(2, newName);
                updateMaster.setString(3, oldCode);
                updateMaster.executeUpdate();
                updateMasterReferences(connection, tableName, oldCode, newCode);
                connection.commit();
                JOptionPane.showMessageDialog(scrollPane,
                        text("基础资料已修改。", "Master data has been modified."),
                        text("修改成功", "Modified Successfully"),
                        JOptionPane.INFORMATION_MESSAGE);
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(scrollPane,
                    text("修改基础资料失败：" + exception.getMessage(),
                            "Failed to modify master data: " + exception.getMessage()),
                    text("修改失败", "Modify Failed"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void updateMasterReferences(Connection connection,
                                               String tableName,
                                               String oldCode,
                                               String newCode) throws SQLException {
        if (!oldCode.equals(newCode)) {
            if ("仓库表".equals(tableName)) {
                updateColumn(connection, "库存表", "库号", oldCode, newCode);
                updateColumn(connection, "操作记录表", "源库号", oldCode, newCode);
                updateColumn(connection, "操作记录表", "目标库号", oldCode, newCode);
            } else if ("针表".equals(tableName)) {
                updateColumn(connection, "库存表", "针号", oldCode, newCode);
                updateColumn(connection, "操作记录表", "针号", oldCode, newCode);
                updateColumn(connection, "结算表", "针号", oldCode, newCode);
            } else if ("员工表".equals(tableName)) {
                updateColumn(connection, "操作记录表", "工号", oldCode, newCode);
            }
        }
    }

    private static void updateColumn(Connection connection,
                                     String tableName,
                                     String columnName,
                                     String oldValue,
                                     String newValue) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE " + quoteIdentifier(tableName)
                        + " SET " + quoteIdentifier(columnName) + " = ? "
                        + "WHERE " + quoteIdentifier(columnName) + " = ?")) {
            statement.setString(1, newValue);
            statement.setString(2, oldValue);
            statement.executeUpdate();
        }
    }

    private static void deleteMasterRecord(JScrollPane scrollPane,
                                           String tableName,
                                           String codeColumn,
                                           String code) {
        int choice = JOptionPane.showConfirmDialog(scrollPane,
                text("确定删除" + masterTableName(tableName)
                                + "中编号为 " + code + " 的资料吗？",
                        "Delete " + masterTableName(tableName)
                                + " record with code " + code + "?"),
                text("删除基础资料", "Delete Master Data"),
                JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE);
        if (choice != JOptionPane.YES_OPTION) {
            return;
        }
        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(
                     "DELETE FROM " + quoteIdentifier(tableName)
                             + " WHERE " + quoteIdentifier(codeColumn) + " = ?")) {
            statement.setString(1, code);
            statement.executeUpdate();
            if ("仓库表".equals(tableName)) {
                deleteColumnRows(connection, "库存表", "库号", code);
            } else if ("针表".equals(tableName)) {
                deleteColumnRows(connection, "库存表", "针号", code);
            }
            JOptionPane.showMessageDialog(scrollPane,
                    text("基础资料已删除。", "Master data has been deleted."),
                    text("删除成功", "Deleted Successfully"),
                    JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(scrollPane,
                    text("删除基础资料失败：" + exception.getMessage(),
                            "Failed to delete master data: " + exception.getMessage()),
                    text("删除失败", "Delete Failed"),
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private static void deleteColumnRows(Connection connection,
                                         String tableName,
                                         String columnName,
                                         String code) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "DELETE FROM " + quoteIdentifier(tableName)
                        + " WHERE " + quoteIdentifier(columnName) + " = ?")) {
            statement.setString(1, code);
            statement.executeUpdate();
        }
    }

    private static void upsertBusinessRow(String tableName,
                                          String codeColumn,
                                          String nameColumn,
                                          String code,
                                          String name) {
        String sql = "INSERT OR REPLACE INTO " + quoteIdentifier(tableName)
                + " (" + quoteIdentifier(codeColumn) + ", "
                + quoteIdentifier(nameColumn) + ") VALUES (?, ?)";
        try (Connection connection = DriverManager.getConnection(DATABASE_URL);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, code);
            statement.setString(2, name);
            statement.executeUpdate();
        } catch (SQLException exception) {
            exception.printStackTrace();
            JOptionPane.showMessageDialog(null,
                    "无法保存记录：" + exception.getMessage(),
                    "保存失败", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static String quoteColumns(String[] columnNames) {
        StringBuilder sql = new StringBuilder();
        for (int index = 0; index < columnNames.length; index++) {
            if (index > 0) {
                sql.append(", ");
            }
            sql.append(quoteIdentifier(columnNames[index]));
        }
        return sql.toString();
    }

    private static String quoteIdentifier(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }

    private static void registerShortcut(JFrame frame, String actionName,
                                         int keyCode, JButton button) {
        frame.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(keyCode,
                        java.awt.event.InputEvent.ALT_DOWN_MASK),
                        actionName);
        frame.getRootPane().getActionMap().put(actionName, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent event) {
                button.doClick();
            }
        });
    }
}

