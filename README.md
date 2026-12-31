# Log Txt Pager（IDEA 插件）

按一个快捷键，把配置好的 txt 文件**按分页**追加到当前活动的运行/调试控制台。

致谢idea插件W-reader作者，参考该插件并沿用书源json进行在线小说的解析

- 第 1 次输出第 1–10 行，第 2 次 11–20 行，依次滚动，读到末尾后回到开头循环
- 跨项目通用，不绑定具体工程
- 只在你手动按快捷键时输出，不会自动跑

## 目录结构

```
log-txt-pager/
├── build.gradle.kts
├── settings.gradle.kts
└── src/main/
    ├── java/com/example/logtxtpager/
    │   ├── PagerSettings.java            # 配置持久化：路径、每页行数、游标、格式模板
    │   ├── PagerSettingsConfigurable.java# Settings → Tools 图形配置页
    │   ├── TemplateFormatter.java        # 占位符模板解析
    │   ├── ConsoleLocator.java           # 定位当前 Run/Debug 控制台
    │   └── PrintNextPageAction.java      # 快捷键动作：分页读 txt 并打印到控制台
    └── resources/META-INF/plugin.xml
```

## 安装现成插件包（推荐）

直接用随附的 `log-txt-pager-0.1.0.zip`（已编译好，无需本机构建）：

1. IDEA → `Settings → Plugins` → 右上角 ⚙ → `Install Plugin from Disk...`
2. 选择 `log-txt-pager-0.1.0.zip`，重启 IDEA 生效。

> 插件 class 已按 Java 17 编译，兼容 2023.3 及以上、JBR17/JBR21 的 IDEA。

## 使用方式

1. 启动一个 Spring Boot 服务，停在它的控制台标签页。
2. 按 `Ctrl+Shift+Alt+T`（或菜单 `Tools → Print Next Txt Page`）。
3. 控制台追加一段 `[TxtPager 行 a-b/总数]` + 对应文本；再按一次输出下一段，读到末尾循环回开头。

## 书源搜索 → 选章节 → 打印

1. 在设置里把 W-Reader 的**整个书源数组**（或单个站点 JSON）粘到「书源规则 JSON」。
2. 在 `Settings → Tools → Log Txt Pager` 点「**搜索书籍并选章节...**」（搜索不设快捷键；也可从菜单 `Tools → Search Book By Source` 打开）。
3. 选站点、输关键字搜索；选中书后点「选择章节」（或双击）拉取目录。
4. 在章节列表里可按标题过滤，选中章节后点「抓取并打印本章」（或双击）。
5. 正文抓取后打印到当前活动运行控制台的第一页，并自动切到 URL 来源；之后用翻页快捷键继续读缓存。
6. **自动续章**：读到本章最后一页时，控制台会提示“再按一次翻页键加载下一章”；再按即按目录顺序抓取并打印下一章第一页。最后一章再按则回到本章开头。加载失败不会推进章节位置，可再次按翻页键重试。
7. 若改用 `Ctrl+Shift+Alt+F` 手动抓单个 URL，会清空书籍目录上下文，此时末尾只在本章内循环，不会续章。

兼容 W-Reader 的 HTML 书源：GET/POST 搜索、`searchRules` 列表选择器、`listMainRules` 目录选择器、`chapterRules.contentElementName` 正文选择器与清洗正则。JSON 接口型书源（`dataBookListRule`）目前只支持搜索结果，目录/正文仍需其 API 规则，暂未覆盖。

> 多开 IDE 窗口时，会选择第一个存在活动运行控制台的窗口打印；找不到控制台时内容已缓存，打开控制台后按翻页键即可。

## URL 书源模式（抓取网页正文）

除了本地 txt，还支持按 W-Reader 风格书源规则抓取单个章节页并分页打印：

1. `Settings → Tools → Log Txt Pager`，内容来源选「书源 URL 抓取」。
2. 填 **章节 URL**（具体某一章正文页）、**页面字符集**（默认 UTF-8，老站可填 GBK）。
3. 把 W-Reader 里该站点的单条规则 JSON 粘到 **书源规则 JSON**。插件只取：
   - `chapterRules.contentElementName`：正文 CSS 选择器（如 `#content`）；
   - `chapterRules.replaceContentOriginalRegex`：清洗规则；
   - `header` / `baseUrl`：请求头（Cookie、UA）与域名。
4. 可选：在「额外清洗正则」里每行写一条删除型正则。
5. 点开服务控制台标签，按 `Ctrl+Shift+Alt+F`（或 `Tools → Fetch Chapter To Console`）抓取并打印第一页；之后用原来的 `Ctrl+Shift+Alt+T` 翻页（读缓存，不重复请求）。

> 说明：这是**单页正文抓取**，暂不支持搜索→选书→目录→自动翻章。需要登录的站点请在 `header` 里填浏览器复制的 Cookie；若页面靠 JS 动态渲染，纯 HTTP 抓取可能拿不到正文。

## 改配置（图形面板）

打开 `Settings → Tools → Log Txt Pager`，可直接填写：

| 字段 | 含义 | 默认值 |
|---|---|---|
| `txtPath` | 要读取的 txt 绝对路径，Windows 用正斜杠 `/` 或双反斜杠 `\\` | `D:/debug.txt` |
| `pageSize` | 每页行数 | `10` |
| `formatTemplate` | 每行输出格式模板 | `[${date}] ${content}` |

配置在 IDEA 本地持久化，重启保留。`offset` 为读取游标，自动维护，无需手改。

**格式模板占位符**：

| 占位符 | 含义 |
|---|---|
| `${date}` | 当前时间 `yyyy-MM-dd HH:mm:ss` |
| `${level}` | 级别（固定 `INFO`） |
| `${processId}` | 进程号 |
| `${separator}` | 分隔符 `\|` |
| `${projectName}` | 当前项目名 |
| `${package}` | 包名（来自 txt，留空） |
| `${content}` | txt 当前行内容 |

示例模板：`${date} ${level} [${projectName}] ${content}`。

## 改快捷键

`plugin.xml` 里 `<action>` 下的：

```xml
<keyboard-shortcut keymap="$default" first-keystroke="ctrl shift alt t"/>
```

改 `first-keystroke` 即可；也可以在 `Settings → Keymap` 里搜 `Print Next Txt Page` 重新绑。

## 本机构建（备选，改代码后）

### 前置条件

- IntelliJ IDEA 2023.3 及以上
- Gradle JVM 选 **17**（Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JVM）
- 插件构建要求 Gradle 9.0+

### 构建与打包

1. IDEA → `File → Open`，选择本目录，作为 Gradle 工程导入。
2. 等待 Gradle 同步（首次会下载 IntelliJ 平台 SDK）。
3. 右侧 Gradle 面板 → `Tasks → intellijPlatform → buildPlugin`，产物在
   `build/distributions/log-txt-pager-0.1.0.zip`。

## 已知限制

- 平台没有"哪个控制台正在输出日志"的现成标记，插件以**当前选中的标签页**作为"当前控制台"；多个服务同时运行时，请先点到目标服务标签再按快捷键。
- 本插件只处理 Run/Debug/Services 运行控制台；内置命令行终端（Terminal）是另一套组件，不在此范围内。
- txt 按 UTF-8 读取；含 BOM 或 GBK 编码时可能乱码，必要时另存为 UTF-8。
- 模板里的 `${package}` 取自 txt 内容，暂无真实包名，输出留空；`${level}` 固定为 `INFO`。

## 目标平台

`build.gradle.kts` 默认 `intellijIdea("2024.3")`。若与本机 IDEA 版本不符，可改为指向本机 IDEA：

```kotlin
dependencies {
    intellijPlatform {
        local("D:/Program Files/JetBrains/IntelliJ IDEA <版本>")
    }
}
```

## 重启后恢复阅读（0.3.0）

选章后自动持久化：书名、完整目录、当前章节下标、本章页偏移、所用书源名（IDE 配置目录下的 `log-txt-pager.xml`）。

- 重启 IDEA 并打开服务控制台后，直接按翻页快捷键，会自动重新抓取上次章节并定位到上次读到的页。
- 也可用菜单 `Tools → Resume Last Chapter` 显式恢复。
- 正文不写入配置（可能很长），恢复时按章节 URL 重新请求一次；链接失效或需要登录时提示重新搜书选章。
- 上次已读到章末时，恢复后提示再按一次翻页键加载下一章，不重复打印已读内容。
<img width="1923" height="761" alt="image" src="https://github.com/user-attachments/assets/9d051acd-af6c-4df2-96df-42c22141a366" />
<img width="768" height="926" alt="image" src="https://github.com/user-attachments/assets/3345886e-8603-4680-9057-3c7e61b1dee1" />

