package riscv_compiler;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter; // 修复：导入文件过滤类
import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class RiscvCompilerGUI extends JFrame {
	private static final long serialVersionUID = 1L; // 序列化版本号
	
    // ==== GUI组件：输入框、按钮、日志区域 ====
    private JTextField projectDirField = new JTextField(30);  // 项目路径输入框
    private JTextField mainCodeField = new JTextField("filename_without_'.type'", 15); // 主代码文件名
    private JTextField linkerScriptField = new JTextField(30); // 链接脚本路径输入框
    private JTextArea logArea = new JTextArea(15, 60); // 日志显示区域
    private JButton compileButton = new JButton("开始编译"); // 编译按钮


    // ==== 构造方法：初始化GUI界面 ====
    public RiscvCompilerGUI() {
        super("RISC-V GCC GUI"); // 窗口标题
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout(10, 10)); // 整体布局（上下左右留10像素空隙）
        add(createInputPanel(), BorderLayout.NORTH); // 顶部：输入区域
        add(new JScrollPane(logArea), BorderLayout.CENTER); // 中间：日志区域（带滚动条）
        logArea.setEditable(false); // 日志区域不可编辑
        logArea.setFont(new Font("Consolas", Font.PLAIN, 12)); // 等宽字体，对齐整齐

        // 编译按钮点击事件
        compileButton.addActionListener(e -> {
            logArea.setText(""); // 清空旧日志
            new CompileWorker().execute(); // 启动后台编译线程（避免界面卡死）
        });

        pack(); // 自动调整窗口大小
        setLocationRelativeTo(null); // 窗口居中显示
    }


    // ==== 创建顶部输入面板（路径选择区） ====
    private JPanel createInputPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5); // 组件间距
        gbc.anchor = GridBagConstraints.WEST; // 左对齐

        // 1. 项目目录（源码所在目录）
        gbc.gridx = 0; gbc.gridy =0;
        panel.add(new JLabel("项目目录："), gbc);
        gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL; gbc.weightx = 1;
        panel.add(projectDirField, gbc);
        gbc.gridx = 2; gbc.fill = GridBagConstraints.NONE; gbc.weightx = 0;
        JButton projectBrowseBtn = new JButton("浏览...");
        projectBrowseBtn.addActionListener(e -> chooseDirectory(projectDirField));
        panel.add(projectBrowseBtn, gbc);

        // 2. 主代码文件名（不含.c）
        gbc.gridx = 0; gbc.gridy = 1;
        panel.add(new JLabel("主代码文件名："), gbc);
        gbc.gridx = 1; gbc.gridwidth = 2; gbc.fill = GridBagConstraints.HORIZONTAL;
        panel.add(mainCodeField, gbc);

        // 3. 链接脚本路径（.lds文件）
        gbc.gridx = 0; gbc.gridy = 2; gbc.gridwidth = 1;
        panel.add(new JLabel("链接脚本："), gbc);
        gbc.gridx = 1; gbc.fill = GridBagConstraints.HORIZONTAL; gbc.weightx = 1;
        panel.add(linkerScriptField, gbc);
        gbc.gridx = 2; gbc.fill = GridBagConstraints.NONE; gbc.weightx = 0;
        JButton linkerBrowseBtn = new JButton("浏览...");
        linkerBrowseBtn.addActionListener(e -> chooseFile(linkerScriptField, "链接脚本", "lds")); // 浏览.lds文件
        panel.add(linkerBrowseBtn, gbc);

        // 4. 编译按钮
        gbc.gridx = 0; gbc.gridy = 3; gbc.gridwidth = 3; gbc.anchor = GridBagConstraints.CENTER;
        panel.add(compileButton, gbc);

        return panel;
    }


    // ==== 辅助方法：选择目录（工具链/项目路径） ====
    private void chooseDirectory(JTextField field) {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY); // 只选目录
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            field.setText(chooser.getSelectedFile().getAbsolutePath()); // 路径显示到输入框
        }
    }


    // ==== 辅助方法：选择文件（链接脚本.lds） ====
    private void chooseFile(JTextField field, String title, String ext) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("选择" + title);
        // 使用FileNameExtensionFilter过滤文件类型（已修复导入问题）
        chooser.setFileFilter(new FileNameExtensionFilter(ext.toUpperCase() + "文件", ext)); 
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            field.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    // ==== 核心：编译任务（后台执行，避免界面卡死） ====
    private class CompileWorker extends SwingWorker<Void, String> {
    	// 自动识别内置工具链路径
        private String getBuiltInToolchainDir() {
            // 获取程序当前运行目录
            String appDir = System.getProperty("user.dir"); 
            String toolchainBinDir = appDir + File.separator + "toolchain" + File.separator + "bin";
            
            // 检查工具链核心文件是否存在（避免打包时遗漏工具链）
            File gccFile = new File(toolchainBinDir + File.separator + "riscv-none-elf-gcc.exe");
            if (!gccFile.exists()) {
                publish("错误：内置工具链缺失！请确保程序目录下存在 toolchain/bin/riscv-none-elf-gcc.exe");
                return null;
            }
            return toolchainBinDir; // 返回工具链bin目录路径（含riscv-none-elf-gcc.exe等工具）
        }
    	
        @Override
        protected Void doInBackground() throws Exception {
        	// 0. 自动获取内置工具链路径（无需用户输入）
            String toolchainDir = getBuiltInToolchainDir();
            if (toolchainDir == null) return null; // 工具链缺失，退出
        	
            // 1. 获取用户输入的参数（路径、文件名）
            String projectDir = projectDirField.getText().trim();
            String mainCode = mainCodeField.getText().trim();
            String linkerScript = linkerScriptField.getText().trim();

            // 2. 检查参数是否完整
            if (projectDir.isEmpty() || mainCode.isEmpty() || linkerScript.isEmpty()) {
                publish("错误：请填写所有路径和参数！");
                return null;
            }

            // 3. 拼接工具路径（RISC-V GCC、OBJCOPY等）
            String riscvGcc = toolchainDir + "\\riscv-none-elf-gcc.exe";
            String objdump = toolchainDir + "\\riscv-none-elf-objdump.exe";
            String objcopy = toolchainDir + "\\riscv-none-elf-objcopy.exe";

            // 4. 检查工具是否存在（避免路径错误）
            if (!new File(riscvGcc).exists()) {
                publish("错误：未找到riscv-none-elf-gcc.exe，请检查工具链路径！");
                return null;
            }

            // 5. 拼接输出文件路径（和原脚本一致）
            String elfOutput = projectDir + "\\" + mainCode + ".elf";
            String mapFile = projectDir + "\\" + mainCode + ".map";
            String asmOutput = elfOutput.replace(".elf", ".s");
            String binOutput = elfOutput.replace(".elf", ".bin");
            String hexOutput = elfOutput.replace(".elf", ".hex");

            // 6. 执行编译命令（按原脚本顺序执行4步）
            publish("===== 开始编译 =====");
            
            // 步骤1：编译生成ELF文件（核心命令）
            String[] gccCommand = {
                riscvGcc,
                "-march=rv32e", "-mabi=ilp32e", // RISC-V架构参数（rv32e/ilp32e）
                "-O3", "-nostdlib", "-flto", "-ffreestanding", // CFLAGS优化选项
                "-ffunction-sections", "-fdata-sections", "-fno-builtin",
                "--specs=nano.specs", "--specs=nosys.specs",
                "-Wl,--build-id=none", "-Wl,-Bstatic", // LDFLAGS链接选项
                "-Wl,-T," + linkerScript, // 链接脚本（用户选择的.lds）
                "-Wl,-Map=" + mapFile, // 生成map文件
                "-L.", 
                "-o", elfOutput, // 输出ELF文件
                projectDir + "\\start.S", // 源文件1：start.S（固定）
                projectDir + "\\" + mainCode + ".c" // 源文件2：主代码.c
            };
            publish("执行编译命令：" + String.join(" ", gccCommand));
            if (!runCommand(gccCommand)) return null; // 执行命令，失败则退出

            // 步骤2：生成反汇编.s文件（objdump -S）
            String[] objdumpCommand = {objdump, "-S", elfOutput};
            publish("\n执行反汇编：" + String.join(" ", objdumpCommand));
            if (!runCommandToFile(objdumpCommand, asmOutput)) return null;

            // 步骤3：生成bin文件（objcopy -O binary）
            String[] binCommand = {objcopy, "-O", "binary", elfOutput, binOutput};
            publish("\n生成bin文件：" + String.join(" ", binCommand));
            if (!runCommand(binCommand)) return null;

            // 步骤4：生成hex文件（objcopy -O verilog）
            String[] hexCommand = {objcopy, "-O", "verilog", "--verilog-data-width", "4", elfOutput, hexOutput};
            publish("\n生成hex文件：" + String.join(" ", hexCommand));
            if (!runCommand(hexCommand)) return null;

            publish("\n===== 编译完成！输出文件在：" + projectDir + " =====");
            return null;
        }

        // 执行命令并将输出显示到日志（修复：处理InterruptedException异常）
        private boolean runCommand(String[] command) throws IOException {
            ProcessBuilder pb = new ProcessBuilder(command);
            pb.redirectErrorStream(true); // 错误输出和标准输出合并
            Process process = pb.start();
            
            // 读取命令输出并显示到日志
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    publish(line); // 通过publish更新日志（线程安全）
                }
            }

            // 等待命令执行完成（修复：捕获InterruptedException异常）
            int exitCode;
            try {
                exitCode = process.waitFor(); // 可能抛出InterruptedException
            } catch (InterruptedException e) {
                publish("编译被中断：" + e.getMessage());
                Thread.currentThread().interrupt(); // 恢复中断状态
                return false;
            }

            if (exitCode != 0) {
                publish("命令执行失败！退出码：" + exitCode);
                return false;
            }
            return true;
        }

        // 执行命令并将输出写入文件（如反汇编.s文件）
        private boolean runCommandToFile(String[] command, String outputFile) throws IOException {
            ProcessBuilder pb = new ProcessBuilder(command);
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            // 将命令输出写入文件（同时显示到日志）
            try (BufferedReader reader = new BufferedReader(
                         new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
                 BufferedWriter writer = new BufferedWriter(
                         new OutputStreamWriter(new FileOutputStream(outputFile), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    writer.write(line + "\n"); // 写入文件
                    publish("[反汇编输出] " + line); // 同时显示到日志
                }
            }

            // 等待命令完成（同样处理InterruptedException）
            int exitCode;
            try {
                exitCode = process.waitFor();
            } catch (InterruptedException e) {
                publish("反汇编被中断：" + e.getMessage());
                Thread.currentThread().interrupt();
                return false;
            }

            if (exitCode != 0) {
                publish("生成" + outputFile + "失败！退出码：" + exitCode);
                return false;
            }
            return true;
        }

        // 更新日志区域（Swing线程安全更新）
        @Override
        protected void process(java.util.List<String> chunks) {
            for (String line : chunks) {
                logArea.append(line + "\n"); // 追加日志到文本区域
                logArea.setCaretPosition(logArea.getDocument().getLength()); // 自动滚动到底部
            }
        }
    }


    // ==== 程序入口：启动GUI ====
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            RiscvCompilerGUI frame = new RiscvCompilerGUI();
            frame.setVisible(true); // 显示窗口
        });
    }
}

