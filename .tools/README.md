# .tools — 本机构建环境（工作区自带）

本目录只为让 **Minecraft 1.12.2 / ForgeGradle 3** 的构建在这台没有系统 JDK 的机器上跑起来。
不是项目源码的一部分，删掉不影响 mod 代码，但删掉后必须重新下载 JDK 才能编译。

## 为什么需要它

本机全盘（C/D/S/G/P）无任何 `java.exe` / `javac.exe`，注册表无 JavaSoft 项，`JAVA_HOME` 为空。
而 1.12.2 线只能用 **JDK 8~10**（ForgeGradle 3 + Gradle 4.9；Java 11+ 直接报
`Unsupported class file major version`）。所以装了一份便携 JDK 8 放在工作区里。

## 内容

| 路径 | 说明 |
|---|---|
| `jdk8u504-b01/` | Temurin（Adoptium）OpenJDK 8u504-b01，Windows x64，约 190 MB，解压即用，不动系统环境变量 |
| `download-jdk8.js` | JDK 下载脚本（先清华 Adoptium 镜像，失败回退 Adoptium API） |
| `fetch.js` | 通用 HTTPS 下载小工具 |
| `bbmodel2java.js` | Blockbench `.bbmodel` → Java `ModelBase` 转换器（`node bbmodel2java.js <in.bbmodel> <类名> [包名] [--pitch 组名]`，结果打到 stdout） |
| `make_ammo_icons.ps1` | 从炮塔弹药模型的 32×32 UV 图集里拼出 16×16 物品图标（`powershell -NoProfile -ExecutionPolicy Bypass -File .tools\make_ammo_icons.ps1`） |

> `make_ammo_icons.ps1` 依赖 PowerShell 的 System.Drawing；本机执行策略禁止直接跑脚本，
> 必须带 `-ExecutionPolicy Bypass`。生成结果直接写进 `src/main/resources/assets/...`。

重新获取 JDK（例如误删了 `jdk8u504-b01/`）：

```powershell
$node = 'C:\Users\admin\AppData\Local\Programs\DeepSeek Harness\resources\runtime\win32-x64\node.exe'
& $node .tools\download-jdk8.js .tools\jdk8.zip
Expand-Archive .tools\jdk8.zip -DestinationPath .tools -Force
```

**为什么用 Node 下载而不是 `Invoke-WebRequest` / `curl`**：在受限进程里 Windows 的 Schannel
拿不到凭证（`AcquireCredentialsHandle failed: SEC_E_NO_CREDENTIALS`），https 一律连接失败；
Node 自带 OpenSSL 与 CA 库，不走 Schannel，所以正常。Gradle/Java 走 JSSE，同样不受影响。

## 构建链怎么接到这份 JDK

两处，都已改好，**不要再用「JAVA_HOME 没设」的思路排查**：

1. `.../TeamytzTGCEAddon/gradlew.bat` —— 启动脚本头部加了一段：`JAVA_HOME` 未设置时，
   自动指向 `<workspace>/.tools/jdk8*`。有系统 JDK 的机器完全不受影响。
   （注意：`.bat` 里只能写 ASCII 注释，中文会被 cmd 按 OEM 代码页读坏并导致语法错乱。）
2. `.../TeamytzTGCEAddon/gradle.properties` —— `org.gradle.java.home` 指向同一份 JDK，
   保证 daemon/编译 JVM 也是 8（路径必须用正斜杠，properties 里反斜杠是转义符）。

已验证的基线：

```
gradlew.bat help   -> BUILD SUCCESSFUL，Gradle 4.9 + ForgeGradle 3.0.197 + Forge 1.12.2-14.23.5.2860
gradlew.bat build  -> BUILD SUCCESSFUL，产出 build/libs/tgceaddon-0.20.27.jar（3.86 MB / 143 classes，
                      已 reobfJar，无 elucent 占位类泄漏，无 techaddon 依赖 jar 打包进产物）
```

本机 Gradle 缓存位置：`C:\Users\admin\.gradle`（wrapper dists + forge_gradle 的 MCP/mapped jar）。
