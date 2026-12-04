# 应用图标

`tauri.conf.json` 中引用的图标文件尚未生成，构建桌面安装包前需先生成：

```bash
# 在 apps/client 目录下，准备一张 1024x1024 的 logo.png 后执行
npx tauri icon ./logo.png
```

该命令会在本目录下生成 `32x32.png`、`128x128.png`、`128x128@2x.png`、`icon.icns`、`icon.ico`
以及 Android / iOS 所需的图标资源。仅 `npm run dev` 的网页开发不受影响。
