# 沐沐雨的装饰 · Mumuyu's Decor

Mumuyu's Decor是一款Minecraft **1.20.1 · Forge** 的装饰方块模组，作用是：可以把 Blockbench 导出的基岩版实体模型+ 贴图做成可放置的装饰方块。并配有了自带的可视化打包器，只需要制作好（`.geo.json`）格式模型以及贴图后物品的其余效果都可以在打包器中编辑并一键导出。导出的文件夹可以直接放置到 `config/mumuyu_decor/custom/<包>/`下作为mod读取并使用的装饰模型。

配套的装饰包编辑器见 [../decor-packager-v3](https://github.com/yw5870950-netizen/decor-packager-v3)

## 特性

- 读取 `config/mumuyu_decor/custom/<包>/` 下的装饰包（`pack.json`、`blocks/*.json`、`assets/...`），运行时烘焙成方块模型 / 方块实体渲染
- 两种渲染方式：`block_model`（省资源）/ `block_entity`（可发光，动画功能计划中）
- 体积 1×1×1 ~ 4×4×4，可多格摆放
- 放置朝向：`player_facing_45` / `player_facing_90` / 固定
- **cube与骨骼命名前缀**：
  - `ysmGlow` / `mmydGlow` —— 发光面
  - `mmydCol` —— 碰撞盒（该骨骼下的 cube 作为碰撞形状，且默认不进行渲染）
  - `mmysit` —— 座位（玩家右键坐下时的定位标，没有该骨骼则不可坐在模型上）
- 旋转过的碰撞 cube 用体素化近似（精度 4~128，默认 16，`shape.voxel` 可调）
- 加载失败会在标题页弹窗提示（按包装汇总）
- 命令：`/mumuyu_decor list`、`/mumuyu_decor info <pack>`（别名 `/mmyd`）
- 可选 **Distant Horizons** 集成（编译期 `compileOnly`，不装 DH 也能正常运行）

## 装饰包

用打包器生成（见上面的配套仓库），也可以手写 `pack.json` / `blocks/*.json`。
**新手先看** → [docs/装饰包快速上手.md](docs/装饰包快速上手.md)（10 分钟从建模到进游戏）

完整字段说明 → [docs/装饰包开发指南.md](docs/装饰包开发指南.md)

## 构建

需要 **JDK 17** 与 **Gradle 8.1.1+**：

```powershell
# Windows 一键
powershell -ExecutionPolicy Bypass -File build.ps1

# 或者手动
gradle build
```

产物：`build/libs/mumuyu_decor-1.0.0.jar`。

> `libs/DistantHorizons-api.jar` 只在编译期用于对接 Distant Horizons，不打包进模组。**仓库里没有提交它**（体积 24MB）；没有它也能直接构建（会自动跳过 DH 集成），需要 DH 集成时把 Distant Horizons 2.4.5 的 API jar 放进 `libs/` 即可。

## 许可

[PolyForm Noncommercial License 1.0.0](LICENSE) —— **仅限非商业用途**（禁止商业使用、再分发时需保留协议与版权声明）；商业授权请另行联系作者。

> **额外许可**：允许将本模组收录、分发到任意整合包（含 CurseForge / Modrinth 等平台），无需另行授权。
