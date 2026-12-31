package com.example.logtxtpager;

import com.intellij.openapi.progress.ProgressIndicator;
import com.intellij.openapi.progress.Task;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.ui.DialogWrapper;
import org.jetbrains.annotations.Nullable;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * 两屏弹窗：搜索书籍 → 展示目录章节；选中章节后抓取正文并打印。
 */
public class SearchBookDialog extends DialogWrapper {

    private static final String CARD_SEARCH = "search";
    private static final String CARD_CHAPTER = "chapter";

    private final Project project;
    private final List<SiteRule> rules;

    private CardLayout cards;
    private JPanel root;

    // 搜索屏
    private JComboBox<SiteRule> sourceBox;
    private JTextField keywordField;
    private JButton searchButton;
    private JLabel searchStatus;
    private DefaultListModel<BookResult> bookModel;
    private JList<BookResult> bookList;

    // 章节屏
    private JLabel chapterTitle;
    private JTextField chapterFilter;
    private DefaultListModel<Chapter> chapterModel;
    private JList<Chapter> chapterList;
    private List<Chapter> allChapters = new ArrayList<>();

    private SiteRule currentRule;
    private BookResult currentBook;

    public SearchBookDialog(@Nullable Project project, List<SiteRule> rules) {
        super(project, true);
        this.project = project;
        this.rules = rules;
        setup();
    }

    public SearchBookDialog(@Nullable Component parent, List<SiteRule> rules, boolean fromSettings) {
        super(parent, true);
        this.project = IdeConsoles.anyProject();
        this.rules = rules;
        setup();
    }

    private void setup() {
        setTitle("搜书并选择章节");
        setOKButtonText("选择章节");
        init();
    }

    @Override
    protected @Nullable JComponent createCenterPanel() {
        cards = new CardLayout();
        root = new JPanel(cards);
        root.add(buildSearchPanel(), CARD_SEARCH);
        root.add(buildChapterPanel(), CARD_CHAPTER);
        root.setPreferredSize(new Dimension(680, 480));
        return root;
    }

    private JComponent buildSearchPanel() {
        JPanel p = new JPanel(new BorderLayout(6, 6));

        sourceBox = new JComboBox<>(rules.toArray(new SiteRule[0]));
        sourceBox.setRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> l, Object v, int i,
                                                          boolean sel, boolean focus) {
                super.getListCellRendererComponent(l, v, i, sel, focus);
                if (v instanceof SiteRule) {
                    SiteRule r = (SiteRule) v;
                    setText((r.name == null || r.name.isEmpty()) ? r.baseUrl : r.name);
                }
                return this;
            }
        });
        keywordField = new JTextField(20);
        searchButton = new JButton("搜索");

        JPanel topLine = new JPanel(new BorderLayout(6, 6));
        topLine.add(sourceBox, BorderLayout.WEST);
        topLine.add(keywordField, BorderLayout.CENTER);
        topLine.add(searchButton, BorderLayout.EAST);

        searchStatus = new JLabel("选择书源、输入关键字，回车或点搜索");
        JPanel north = new JPanel(new BorderLayout(4, 4));
        north.add(topLine, BorderLayout.NORTH);
        north.add(searchStatus, BorderLayout.SOUTH);
        p.add(north, BorderLayout.NORTH);

        bookModel = new DefaultListModel<>();
        bookList = new JList<>(bookModel);
        p.add(new JScrollPane(bookList), BorderLayout.CENTER);

        JButton copyUrl = new JButton("复制书籍链接");
        copyUrl.addActionListener(e -> copyBookUrl());
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bottom.add(copyUrl);
        p.add(bottom, BorderLayout.SOUTH);

        searchButton.addActionListener(e -> doSearch());
        keywordField.addActionListener(e -> doSearch());
        bookList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() >= 2) {
                    proceedFromSearch();
                }
            }
        });
        return p;
    }

    private JComponent buildChapterPanel() {
        JPanel p = new JPanel(new BorderLayout(6, 6));

        chapterTitle = new JLabel("章节列表");
        chapterFilter = new JTextField();
        chapterFilter.putClientProperty("JTextField.placeholderText", "输入章节名过滤");

        JPanel north = new JPanel(new BorderLayout(4, 4));
        north.add(chapterTitle, BorderLayout.NORTH);
        north.add(chapterFilter, BorderLayout.SOUTH);
        p.add(north, BorderLayout.NORTH);

        chapterModel = new DefaultListModel<>();
        chapterList = new JList<>(chapterModel);
        p.add(new JScrollPane(chapterList), BorderLayout.CENTER);

        JButton back = new JButton("返回搜索结果");
        back.addActionListener(e -> {
            cards.show(root, CARD_SEARCH);
            setOKButtonText("选择章节");
        });
        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.LEFT));
        bottom.add(back);
        p.add(bottom, BorderLayout.SOUTH);

        chapterFilter.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { applyFilter(); }
            @Override public void removeUpdate(DocumentEvent e) { applyFilter(); }
            @Override public void changedUpdate(DocumentEvent e) { applyFilter(); }
        });
        chapterList.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() >= 2) {
                    proceedFromChapter();
                }
            }
        });
        return p;
    }

    private void applyFilter() {
        String kw = chapterFilter.getText() == null ? "" : chapterFilter.getText().trim();
        chapterModel.clear();
        for (Chapter c : allChapters) {
            if (kw.isEmpty() || c.title.contains(kw)) {
                chapterModel.addElement(c);
            }
        }
    }

    @Override
    protected void doOKAction() {
        String visible = currentCard();
        if (CARD_SEARCH.equals(visible)) {
            proceedFromSearch();
        } else {
            proceedFromChapter();
        }
    }

    private String currentCard() {
        for (Component c : root.getComponents()) {
            if (c.isVisible()) {
                return c == root.getComponent(0) ? CARD_SEARCH : CARD_CHAPTER;
            }
        }
        return CARD_SEARCH;
    }

    private void proceedFromSearch() {
        BookResult book = bookList.getSelectedValue();
        currentRule = (SiteRule) sourceBox.getSelectedItem();
        if (book == null) {
            searchStatus.setText("请先选中一本书。");
            return;
        }
        if (book.url == null || book.url.isEmpty()) {
            searchStatus.setText("该书没有可用链接，无法获取目录（JSON 源可能缺少 bookUrl 映射）。");
            return;
        }
        currentBook = book;
        loadChapters();
    }

    private void proceedFromChapter() {
        Chapter chapter = chapterList.getSelectedValue();
        if (chapter == null) {
            return;
        }
        int index = allChapters.indexOf(chapter);
        if (index < 0) {
            index = 0;
        }
        String bookName = currentBook == null ? "" : currentBook.name;
        ChapterOpenRunner.open(project, allChapters, index, currentRule, bookName);
        close(OK_EXIT_CODE);
    }

    private void loadChapters() {
        searchStatus.setText("正在加载《" + currentBook.name + "》目录...");
        String charset = PagerSettings.getInstance().getState().charset;

        new Task.Backgroundable(project, "加载章节目录", true) {
            private List<Chapter> chapters;
            private String error;

            @Override
            public void run(ProgressIndicator indicator) {
                try {
                    chapters = ChapterCatalogClient.fetchChapters(currentBook.url, currentRule, charset);
                } catch (Exception ex) {
                    error = ex.getMessage() == null ? ex.toString() : ex.getMessage();
                }
            }

            @Override
            public void onSuccess() {
                if (error != null) {
                    searchStatus.setText("目录加载失败：" + error);
                    return;
                }
                allChapters = chapters;
                chapterTitle.setText("《" + currentBook.name + "》 共 " + chapters.size() + " 章");
                chapterFilter.setText("");
                applyFilter();
                cards.show(root, CARD_CHAPTER);
                setOKButtonText("抓取并打印本章");
            }
        }.queue();
    }

    private void doSearch() {
        SiteRule rule = (SiteRule) sourceBox.getSelectedItem();
        String keyword = keywordField.getText() == null ? "" : keywordField.getText().trim();
        if (rule == null) {
            searchStatus.setText("没有可用书源，请先在设置里粘贴书源 JSON。");
            return;
        }
        if (keyword.isEmpty()) {
            searchStatus.setText("请输入搜索关键字。");
            return;
        }

        searchButton.setEnabled(false);
        bookModel.clear();
        searchStatus.setText("搜索中：" + keyword + " ...");
        String charset = PagerSettings.getInstance().getState().charset;

        new Task.Backgroundable(project, "搜索书籍", true) {
            private List<BookResult> results;
            private String error;

            @Override
            public void run(ProgressIndicator indicator) {
                try {
                    results = SearchClient.search(rule, keyword, charset);
                } catch (Exception ex) {
                    error = ex.getMessage() == null ? ex.toString() : ex.getMessage();
                }
            }

            @Override
            public void onSuccess() {
                searchButton.setEnabled(true);
                if (error != null) {
                    searchStatus.setText("搜索失败：" + error);
                    return;
                }
                if (results == null || results.isEmpty()) {
                    searchStatus.setText("没有解析到结果，可能选择器不匹配或站点需要登录。");
                    return;
                }
                results.forEach(bookModel::addElement);
                searchStatus.setText("共 " + results.size() + " 条；选中后点“选择章节”或双击。");
            }
        }.queue();
    }

    private void copyBookUrl() {
        BookResult selected = bookList.getSelectedValue();
        if (selected == null || selected.url == null || selected.url.isEmpty()) {
            searchStatus.setText("没有可复制的链接。");
            return;
        }
        Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(selected.url), null);
        searchStatus.setText("已复制：" + selected.url);
    }
}
