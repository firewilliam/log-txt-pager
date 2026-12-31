package com.example.logtxtpager;

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import org.jetbrains.annotations.NotNull;

/**
 * 插件配置持久化：txt 文件路径、每页行数、当前读取游标。
 * 状态由 IDE 自动序列化到本地配置文件，重启 IDEA 后保留。
 */
@State(name = "LogTxtPagerSettings", storages = @Storage("log-txt-pager.xml"))
public class PagerSettings implements PersistentStateComponent<PagerSettings.State> {

    public static class State {
        /** 要读取的 txt 文件绝对路径（Windows 用正斜杠或双反斜杠）。 */
        @NotNull
        public String txtPath = "D:/debug.txt";

        /** 每页输出的行数。 */
        public int pageSize = 10;

        /** 单行内容超过该字数时自动折行，每个续行同样套格式前缀；0 表示不折行。 */
        public int wrapChars = 40;

        /** 当前章打开后后台预取后续多少章并缓存；0 表示关闭预取。 */
        public int prefetchChapters = 2;

        /** 下一段的起始行号（从 0 开始），读到末尾后回到 0 循环。 */
        public int offset = 0;

        /**
         * 每行输出的格式模板。可用占位符：
         * ${date} 时间、${level} 级别、${processId} 进程号、${separator} 分隔符、
         * ${projectName} 项目名、${package} 包名、${content} 文本内容。
         */
        @NotNull
        public String formatTemplate = "[${date}] ${content}";

        /** 内容来源：TXT=本地文件，URL=按书源规则抓取章节页。 */
        @NotNull
        public String sourceMode = "TXT";

        /** URL 模式下要抓取的章节正文页地址。 */
        @NotNull
        public String chapterUrl = "";

        /** W-Reader 风格的单站点书源规则 JSON（只取正文相关字段）。 */
        @NotNull
        public String siteRuleJson = "";

        /** 抓取页面字符集，如 UTF-8 / GBK；留空则按 UTF-8。 */
        @NotNull
        public String charset = "UTF-8";

        /** 额外清洗正则，每行一条，命中的文本会被删除（在选择器提取之后执行）。 */
        @NotNull
        public String cleanRegexLines = "";

        // ===== 上次阅读进度（重启后恢复，无需重新搜书选章）=====

        /** 上次阅读的书名。 */
        @NotNull
        public String lastBookName = "";

        /** 上次书籍的完整目录 JSON（List&lt;Chapter&gt;）。 */
        @NotNull
        public String lastChaptersJson = "";

        /** 上次读到的章节下标。 */
        public int lastChapterIndex = -1;

        /** 当前章已读到的行偏移（下一页起始行）。 */
        public int lastChapterOffset = 0;

        /** 上次使用的书源名称，用于从书源数组中匹配对应规则。 */
        @NotNull
        public String lastSourceName = "";
    }

    private State myState = new State();

    public static PagerSettings getInstance() {
        return ApplicationManager.getApplication().getService(PagerSettings.class);
    }

    @Override
    public @NotNull State getState() {
        return myState;
    }

    @Override
    public void loadState(@NotNull State state) {
        myState = state;
    }
}
