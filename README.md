# HA 开关（Home Assistant 桌面开关）

一个不依赖任何第三方服务、直接走 Home Assistant REST API 的安卓小工具：

- **桌面小部件**：每个设备一行，点一下即切换（toggle），显示「开 / 关」状态，每 30 分钟及每次点击后自动刷新。
- **通知栏快捷开关**：6 个槽位各绑定一个设备，下拉通知栏 → 编辑 → 把「HA xxx」拖出来，点磁贴即切换，亮起表示设备开着。
- **固定到桌面**：每个设备可单独固定成快捷方式（Android 8+ 桌面支持时），点图标直接切换。
- **DDNS 友好**：每次请求都自行向配置的 DNS 服务器（默认 223.5.5.5、119.29.29.29）发 UDP 查询，不使用系统/路由器缓存的旧记录；连接池不复用，所以 DDNS 更新后立刻生效。

## 使用

1. 安装 `ha-switch-1.1.0.apk`（debug 签名，直接安装即可）。
2. 打开应用，填写 DDNS 域名、端口（默认 8123）、是否 HTTPS，粘贴 HA 的长期访问令牌
   （HA → 左下角用户 → 安全 → 长期访问令牌 → 创建）。
3. 点「保存并测试连接」，应显示「连接成功 ✓」和本次解析到的 IP。
4. 「添加设备」→「从 HA 选择」会读取全部实体（支持搜索），选好保存；动作可选切换 / 开 / 关 / 自定义服务。
5. 桌面长按 → 小组件 → 「HA 开关」；或在设备卡片点「固定到桌面」。

## 可选设置

- **DNS 服务器**：留空用阿里 / 腾讯公共 DNS；可填路由器或运营商 DNS。
- **解析失败时回退系统 DNS**：默认关闭，避免用到缓存。
- **信任所有证书**：仅自签名证书时开启，有安全风险。

## 开发

```bash
ANDROID_HOME=<SDK 路径> gradle assembleRelease   # 产物：app/build/outputs/apk/release/
gradle testDebugUnitTest        # DNS 报文解析 + 本机假 DNS 服务器 UDP 测试
```

源码结构（`app/src/main/java/com/dsh/haswitch/`）：

| 文件 | 作用 |
| --- | --- |
| `FreshDns.java` | 自定义 OkHttp `Dns`，每次 UDP 查询，不缓存 |
| `DnsMessage.java` | DNS 报文构造/解析（A、CNAME，压缩指针） |
| `HaApi.java` | HA REST 封装：测试、读状态、调服务 |
| `MainActivity.java` | 设置与设备管理 |
| `HaWidgetProvider.java` / `WidgetActionReceiver.java` | 桌面小部件 |
| `HaTileService.java` / `tiles/Tile1-6.java` | 通知栏（快捷设置）磁贴 |
| `ShortcutHelper.java` / `ToggleActivity.java` / `CreateShortcutActivity.java` | 桌面快捷方式 |
