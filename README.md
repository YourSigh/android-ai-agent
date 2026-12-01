# Android AI Agent Runtime

**Event-driven screen perception + AI input companion + device actions.**

独立 Android Kotlin SDK 与设置型 Demo App。核心无需 Expo / React Native。

```text
Screen
  ↓
Accessibility / Screenshot
  ↓
Diff / ROI / Visual State
  ↓
AgentSession
  ↓
AI Suggestion / User-confirmed Action
  ↓
Observe / Verify
```

## 快速开始

需要 JDK 17、Android SDK 36，最低 Android 11 / API 30。

```sh
# local.properties（本地文件，禁止提交）
# sdk.dir=/your/Android/sdk
./gradlew :demo-app:assembleDebug
./gradlew :perception-core:test :agent-core:test :providers:test :agent-runtime:testDebugUnitTest
./gradlew lint
adb install -r demo-app/build/outputs/apk/debug/demo-app-debug.apk
```

打开 App 即设置页：

1. 手动填写 **模型 URL、API Key、模型名** 并保存。没有预置、导入或读取 countdown 模型配置。
2. URL 支持 HTTPS base URL（如 `https://your-provider/v1`）或完整 `/chat/completions` URL。供应商须兼容 OpenAI Chat Completions。
3. 允许“手动请求上传上下文”。需要图片理解时另填支持图片的视觉模型名。
4. 系统无障碍设置中启用“AI 输入助手”，返回 App 点击“启动助手”。
5. 切换到支持无障碍编辑节点的 App，点击输入框；键盘左上方出现无背景 AI 星星。
6. 点星星生成 → 点填入图标。填入替换原草稿，发送仍由用户自己完成。
7. 点击悬浮球可打开聊天小窗；输入“打开微信”或“打开 Chrome”可启动已安装应用，无需模型配置。重名/部分匹配时先点选应用，排除名单依然生效。配置视觉模型并为当前应用授权一次后，发送聊天问题会自动带上当前页，不用逐条切换。不发问就不上传；可为该应用选“此应用仅文字”，或在隐私设置全局关闭。开启本地变化检测后仍可单独点“识别局部变化”。

使用 Accessibility Overlay，**不需要 SYSTEM_ALERT_WINDOW 权限**。未开启观察时不读取屏幕。系统服务是否已绑定与用户是否启用是不同状态。

## 正式签名安装包

使用 `./gradlew :demo-app:assembleRelease` 生成 `demo-app/build/outputs/apk/release/demo-app-release.apk`。本地签名与密钥备份说明见 [Release 构建](docs/RELEASE.md)。

## 当前功能

- Kotlin 多模块，Compose 设置页、聊天小窗和输入建议条。
- 42dp 悬浮球可拖动、贴边，默认星形图标可换成自己选择的图片或恢复默认；也可切换 8dp 侧边条（20dp × 68dp 触控区），向内滑动打开、长按拖动。两种模式分别记住位置。
- 蓝紫主题聊天小窗（默认约 304 × 390dp，不透出底层文字）；拖顶部短横线移动，拖右下角调整宽高，位置和尺寸会保留。底部是一体式输入栏，发送键嵌在栏内，和缩放角分开；支持复制回复、键盘避让和收起后保留草稿/回复。默认「仅文字」，聊天中可切换「下条附当前页」后发送；完整页面截图不依赖局部变化检测。
- 键盘显示且有可用输入框时，只显示无背景 18dp 星星（40dp 点击区域）；点击才请求模型。半透明蓝紫回复条横向铺满（两侧各留 8dp），AI 图标后直接排回复文字，自动换行，44–112dp 高度封顶后内部滚动；右侧三个紧凑图标用于重新生成/填入/收起。
- 首次键盘引导未确认会重复出现；只有点击“知道了”或 AI 星星后才持久记录已读。键盘收起时直接隐藏入口并取消输入建议请求，不跟着收起动画向下滑。键盘信号绕过页面扫描延迟；预热并复用建议窗口，跳过重复窗口布局，页面树扫描放到后台。
- 无障碍窗口、内容、滚动、焦点、文字变化事件，结构化 ScreenState。
- 输入节点定位，建议绑定输入框身份及草稿；切换焦点取消请求，填入前重新校验。
- 可选、本地、事件触发且限频的截图；灰度块差分、连通区域合并和 ROI。
- 聊天随问识屏仅在用户发送且已有应用/模型授权时上传该应用窗口；手动局部识别单独走 ROI。
- OpenAI-compatible 文本请求及 SSE 流式聊天，取消请求会取消网络调用。
- Keystore 加密保存 API Key；Demo 禁止备份与设置页截图。
- 手动 SetText / Back / Click / Scroll 与目标状态验证；聊天中的明确“打开应用名/包名”指令在本地执行 OpenApp，并检查前台应用。应用列表不上传给模型，模型回答不能自动触发操作。
- 应用排除名单，自动发送关闭；密码子树不进入上下文。
- Embedded Host 示例不依赖无障碍服务，可供后续 Expo Module 包装。

## 模块

见 [架构说明](docs/ARCHITECTURE.md)。每个模块有 README；`agent-runtime` 是 Android Host 集成入口。

`-PincludeDemo=false` 不加载 Demo 模块，可验证宿主独立性。

Core 模块为 Kotlin/JVM JAR，Android 模块为 AAR。每个 Android Library 可独立构建，依赖仍由 Gradle 解析：

```sh
./gradlew -PincludeDemo=false :agent-runtime:assembleRelease :android-perception:assembleRelease :android-overlay:assembleRelease
```

AAR 不自动打包其他 AAR/JAR。集成时使用项目依赖，或发布包含传递依赖的 Maven 元数据；禁止只拷贝一个 AAR 就假定 SDK 完整。

## 截图与权限边界

API 34+ 截取当前应用窗口；API 30–33 短暂隐藏自己的 Overlay 后截图。安全窗口截图失败时显示错误，不尝试绕过。节点不可编辑、不支持 ACTION_SET_TEXT 时无法填入；WebView、自绘界面等需要逐 App 验证。

无障碍事件不覆盖所有像素变化。V0 不持续轮询，因此视频 / Canvas 变化可能需要手动刷新。截图采样至少间隔一秒，后台帧仅驻留内存。输入条空间不足时收起，仍可使用悬浮球入口。

默认不上传上下文、不截图。排除名单按包名配置，无法可靠自动识别所有银行/支付应用。请在启用前补充敏感应用包名。Click 的标签限制只提供保守保护，不构成完整交易识别；所有动作必须由用户触发，模型无自动执行入口。

## 验收

查看 [验证记录](docs/VALIDATION.md) 与 [手动检查表](docs/QA.md)。不把编译成功等同于跨 App 兼容验证。

## 后续迁回 Expo

创建 `expo-ai-agent` 使用 Expo Modules API 包装 `agent-runtime`；Global Host 的服务和窗口留在 Kotlin，JS 只接收状态、设置和建议事件。Embedded Host 直接接收当前 App 的结构化上下文，无需无障碍。首版不包含 Expo Module，也不修改 countdown。

## License / 素材

代码和默认悬浮球图标使用 [Apache-2.0](LICENSE)。
