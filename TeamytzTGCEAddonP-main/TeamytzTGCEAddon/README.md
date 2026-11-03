# Tech Guns Community Edition Addon

## 简介

这是由异天庄团队开发的科技枪社区版的拓展mod，这个mod是为整合包《征途，守望·大远征》量身定做的，加入了新的武器，护甲，敌人，机器，材料等。

！！！注意！！！
本项目使用了AI工具进行维护和开发，谨慎参考

## 功能特性

### 新武器：

加入了灵感来源于《战锤40k》的一些武器，如链锯剑，动力锤，爆弹枪等。

## 安装方法

1. 确保已安装Minecraft Forge 1.12.2
2. 安装科技枪社区版（Tech Guns CE）2.1.3或更高版本
3. 将本Mod的jar文件放入游戏的mods文件夹
4. 启动游戏

## 兼容性

本Mod的兼容性可参考科技枪社区版，暂无确定的不兼容信息，有问题可以在issue上报告。

<br />

## 多人游戏支持

本Mod完全支持多人游戏，所有武器和物品都可以在服务器上正常使用。

## 开发信息

- **版本**: 0.31.0（真值在 `build.gradle` 的 `version` 与 `TGCEAddon.VERSION`，两处必须一致）
- **Minecraft版本**: 1.12.2
- **Forge版本**: 14.23.5.2860（ForgeGradle 3 / Gradle 4.9 / MCP snapshot 20171003-1.12 / Java 8）
- **前置**: 科技枪社区版 2.2.0.1（`libs/techguns-2.2.0.1.jar`，compileOnly）
- **开发团队**: TeamYTZ

### 版本号规则

`0.<大更新>.<小更新或修复>`：功能成体系地增加时进位中间位，修 bug / 调表现只加末位。
**每次改动都要升版本号**，并同步 `build.gradle` 与 `TGCEAddon.VERSION` 两处。

### 构建与回档

```powershell
# 构建（本机无系统 JDK，gradlew.bat 会自动用工作区 .tools/ 里的便携 JDK 8）
cd TeamytzTGCEAddonP-main\TeamytzTGCEAddon
.\gradlew.bat build          # 产物 build\libs\tgceaddon-<版本>.jar（已 reobf，旧版本不删）

# 回档（仓库根 = 工作区根 S:\mc\mod\TGCEAddon）
git log --oneline            # 看每次更新的版本与说明
git show <提交>              # 看某次改了什么
git revert <提交>            # 撤销某次改动（保留历史，推荐）
git checkout <提交> -- <路径>  # 只把某个文件恢复到某个版本
```

每次 mod 更新完成后：升版本号 → `gradlew.bat build` → 同步到测试实例
`G:\MC\.minecraft\versions\tgaddontest\mods`（**删掉旧版本 jar，只留新的**）→ `git commit`。

> **本地构建注意事项（0.35.1 已定位并修复）**
>
> **构建卡死（compileJava 无任何输出地挂 10~30 分钟，偶发又能秒过）的真正原因：网络。**
> ForgeGradle 3 在配置与编译阶段会主动访问 `https://maven.minecraftforge.net/`（证书校验、版本清单等），
> **`--offline` 并不能阻止这些请求**。这台机器访问该域名长时间无响应，于是 JVM 卡在 socket 读上。
> 之前怀疑的内存不足、worker 数、增量编译缓存都只是表象。
>
> 现在 `gradle.properties` 里已经处理掉：
> ```properties
> # 1) 关掉 FG 的证书校验
> systemProp.net.minecraftforge.gradle.test_certs=false
> # 2) 网络请求快速失败：超时压到 1.5 秒 + 代理指向无人监听的 127.0.0.1:9
> org.gradle.jvmargs=-Xmx1500m -Dsun.net.client.defaultConnectTimeout=1500 \
>   -Dsun.net.client.defaultReadTimeout=1500 \
>   -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=9 \
>   -Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=9
> ```
> 效果：同一份代码从"挂 15~30 分钟"变成 **49 秒构建完成**，且可重复。
>
> 其它仍然成立的两条经验：
>
> 1. **别用 `gradle clean`**。它会连 `build\fg_cache`（ForgeGradle 缓存的已映射 Minecraft 与 SRG→MCP 映射）一起删掉，
>    重建要十几到几十分钟。要清产物就删 `build\classes`、`build\libs`、`build\tmp`。
> 2. 若 `fg_cache` 将来被删、需要真正联网初始化时，把 `org.gradle.jvmargs` 里的
>    `-Dhttp.proxy*` / `-Dhttps.proxy*` 与超时参数临时去掉一次即可。

## 许可证

本Mod遵循相关开源协议，详情请查看LICENSE文件。

## 联系方式

如有问题或建议，请通过GitHub Issues联系我们。

## 致谢

感谢科技枪团队创建了原版Mod，为本扩展提供了基础。
