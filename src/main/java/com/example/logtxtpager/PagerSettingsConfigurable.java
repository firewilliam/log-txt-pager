package com.example.logtxtpager;

import com.intellij.openapi.options.Configurable;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import java.awt.*;
import java.io.File;
import java.util.List;

/**
 * Settings → Tools → Log Txt Pager 配置页：
 * 本地 txt / 书源 URL 两种来源，以及分页、格式模板、书源规则等参数。
 */
public class PagerSettingsConfigurable implements Configurable {

    private static final String MODE_TXT = "本地 TXT 文件";
    private static final String MODE_URL = "书源 URL 抓取";

    private JPanel panel;
    private JComboBox<String> sourceModeBox;
    private JTextField txtPathField;
    private JTextField pageSizeField;
    private JTextField wrapCharsField;
    private JTextField templateField;
    private JTextField chapterUrlField;
    private JTextField charsetField;
    private JTextField prefetchField;
    private JTextArea siteRuleArea;
    private JTextArea cleanRegexArea;

    @Override
    public JComponent createComponent() {
        panel = new JPanel(new GridBagLayout());
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 6, 5, 6);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.NORTHWEST;

        int row = 0;

        // 来源模式
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 0;
        panel.add(new JLabel("内容来源："), c);
        c.gridx = 1;
        c.weightx = 1;
        sourceModeBox = new JComboBox<>(new String[]{MODE_TXT, MODE_URL});
        panel.add(sourceModeBox, c);
        row++;

        // txt 路径
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 0;
        panel.add(new JLabel("txt 文件路径："), c);
        c.gridx = 1;
        c.weightx = 1;
        txtPathField = new JTextField();
        panel.add(txtPathField, c);
        c.gridx = 2;
        c.weightx = 0;
        JButton browse = new JButton("浏览...");
        browse.addActionListener(e -> chooseFile());
        panel.add(browse, c);
        row++;

        // 每页行数
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 0;
        panel.add(new JLabel("每页行数："), c);
        c.gridx = 1;
        c.weightx = 1;
        pageSizeField = new JTextField();
        panel.add(pageSizeField, c);
        row++;

        // 每行折行字数
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 0;
        panel.add(new JLabel("每行折行字数（0=不折行）："), c);
        c.gridx = 1;
        c.weightx = 1;
        wrapCharsField = new JTextField();
        panel.add(wrapCharsField, c);
        row++;

        // 格式模板
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 0;
        panel.add(new JLabel("输出格式模板："), c);
        c.gridx = 1;
        c.weightx = 1;
        templateField = new JTextField();
        panel.add(templateField, c);
        row++;

        // URL 分组标题
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 3;
        JSeparator sep = new JSeparator();
        panel.add(sep, c);
        row++;
        c.gridy = row;
        JPanel urlHeader = new JPanel(new BorderLayout());
        JLabel urlTitle = new JLabel("书源 URL 模式（搜索 / 抓取章节正文）");
        urlTitle.setFont(urlTitle.getFont().deriveFont(Font.BOLD));
        urlHeader.add(urlTitle, BorderLayout.WEST);
        JButton searchButton = new JButton("搜索书籍并选章节...");
        searchButton.addActionListener(e -> openSearchDialog());
        urlHeader.add(searchButton, BorderLayout.EAST);
        panel.add(urlHeader, c);
        row++;

        // 章节 URL
        c.gridwidth = 1;
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 0;
        panel.add(new JLabel("章节 URL："), c);
        c.gridx = 1;
        c.gridwidth = 2;
        c.weightx = 1;
        chapterUrlField = new JTextField();
        panel.add(chapterUrlField, c);
        row++;

        // 字符集
        c.gridwidth = 1;
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 0;
        panel.add(new JLabel("页面字符集："), c);
        c.gridx = 1;
        c.gridwidth = 2;
        c.weightx = 1;
        charsetField = new JTextField();
        panel.add(charsetField, c);
        row++;

        // 预取章数
        c.gridwidth = 1;
        c.gridx = 0;
        c.gridy = row;
        c.weightx = 0;
        panel.add(new JLabel("自动预取后续章数（0=关闭）："), c);
        c.gridx = 1;
        c.gridwidth = 2;
        c.weightx = 1;
        prefetchField = new JTextField();
        panel.add(prefetchField, c);
        row++;

        // 书源 JSON
        c.gridx = 0;
        c.gridy = row;
        c.gridwidth = 3;
        panel.add(new JLabel("W-Reader 书源规则 JSON（单个站点或整个书源数组；搜索取 searchRules，正文取 chapterRules）："), c);
        row++;
        c.gridy = row;
        c.weighty = 1;
        siteRuleArea = new JTextArea(6, 60);
        siteRuleArea.setLineWrap(true);
        JScrollPane ruleScroll = new JScrollPane(siteRuleArea);
        panel.add(ruleScroll, c);
        row++;

        // 额外正则
        c.weighty = 0;
        c.gridy = row;
        panel.add(new JLabel("额外清洗正则（每行一条，命中即删除；# 开头为注释）："), c);
        row++;
        c.gridy = row;
        c.weighty = 0.5;
        cleanRegexArea = new JTextArea(3, 60);
        cleanRegexArea.setLineWrap(true);
        JScrollPane regexScroll = new JScrollPane(cleanRegexArea);
        panel.add(regexScroll, c);
        row++;

        // 占位符提示
        c.weighty = 0;
        c.gridy = row;
        JLabel hint = new JLabel("模板占位符：${date} ${level} ${processId} ${separator} ${projectName} ${package} ${content}");
        hint.setFont(hint.getFont().deriveFont(11f));
        panel.add(hint, c);

        reset();

        JScrollPane outer = new JScrollPane(panel);
        outer.setBorder(BorderFactory.createEmptyBorder());
        return outer;
    }

    private void chooseFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.FILES_ONLY);
        if (chooser.showOpenDialog(panel) == JFileChooser.APPROVE_OPTION) {
            File file = chooser.getSelectedFile();
            if (file != null) {
                txtPathField.setText(file.getAbsolutePath());
            }
        }
    }

    private void openSearchDialog() {
        // 先把当前表单（尤其刚粘贴的书源 JSON）写入持久化状态
        apply();
        List<SiteRule> rules = SiteRule.parseAll(PagerSettings.getInstance().getState().siteRuleJson);
        if (rules.isEmpty()) {
            JOptionPane.showMessageDialog(panel, "请先在“书源规则 JSON”框里粘贴书源（单个站点或整个数组）。");
            return;
        }
        new SearchBookDialog(panel, rules, true).show();
    }

    @Override
    public boolean isModified() {
        PagerSettings.State s = PagerSettings.getInstance().getState();
        return !modeLabel(s.sourceMode).equals(sourceModeBox.getSelectedItem())
                || !txtPathField.getText().trim().equals(s.txtPath)
                || !pageSizeField.getText().trim().equals(String.valueOf(s.pageSize))
                || !wrapCharsField.getText().trim().equals(String.valueOf(s.wrapChars))
                || !templateField.getText().equals(s.formatTemplate)
                || !chapterUrlField.getText().trim().equals(s.chapterUrl)
                || !charsetField.getText().trim().equals(s.charset)
                || !prefetchField.getText().trim().equals(String.valueOf(s.prefetchChapters))
                || !siteRuleArea.getText().equals(s.siteRuleJson)
                || !cleanRegexArea.getText().equals(s.cleanRegexLines);
    }

    @Override
    public void apply() {
        PagerSettings.State s = PagerSettings.getInstance().getState();
        s.sourceMode = MODE_URL.equals(sourceModeBox.getSelectedItem()) ? "URL" : "TXT";
        s.txtPath = txtPathField.getText().trim();
        try {
            s.pageSize = Math.max(1, Integer.parseInt(pageSizeField.getText().trim()));
        } catch (NumberFormatException ex) {
            s.pageSize = 10;
        }
        try {
            s.wrapChars = Math.max(0, Integer.parseInt(wrapCharsField.getText().trim()));
        } catch (NumberFormatException ex) {
            s.wrapChars = 40;
        }
        String template = templateField.getText();
        s.formatTemplate = (template == null || template.isEmpty()) ? "${content}" : template;
        s.chapterUrl = chapterUrlField.getText().trim();
        s.charset = charsetField.getText().trim();
        try {
            s.prefetchChapters = Math.max(0, Integer.parseInt(prefetchField.getText().trim()));
        } catch (NumberFormatException ex) {
            s.prefetchChapters = 2;
        }
        s.siteRuleJson = siteRuleArea.getText();
        s.cleanRegexLines = cleanRegexArea.getText();
    }

    @Override
    public void reset() {
        PagerSettings.State s = PagerSettings.getInstance().getState();
        sourceModeBox.setSelectedItem("URL".equalsIgnoreCase(s.sourceMode) ? MODE_URL : MODE_TXT);
        txtPathField.setText(s.txtPath);
        pageSizeField.setText(String.valueOf(s.pageSize));
        wrapCharsField.setText(String.valueOf(s.wrapChars));
        templateField.setText(s.formatTemplate);
        chapterUrlField.setText(s.chapterUrl);
        charsetField.setText(s.charset);
        prefetchField.setText(String.valueOf(s.prefetchChapters));
        siteRuleArea.setText(s.siteRuleJson);
        cleanRegexArea.setText(s.cleanRegexLines);
    }

    private static String modeLabel(String mode) {
        return "URL".equalsIgnoreCase(mode) ? MODE_URL : MODE_TXT;
    }

    @Override
    public String getDisplayName() {
        return "Log Txt Pager";
    }

    @Override
    public @Nullable String getHelpTopic() {
        return null;
    }

    @Override
    public void disposeUIResources() {
        panel = null;
    }
}
