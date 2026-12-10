// 🖥️ DriveCast TV for Windows: the web page in its own window, without the browser's walls (CORS, http streams on https),
// so channels play here as they do on the TV. F11 full screen.
const { app, BrowserWindow, Menu } = require('electron');
const URL = 'https://mazendevloper.github.io/drivecast-tv/';
app.commandLine.appendSwitch('autoplay-policy', 'no-user-gesture-required');
app.whenReady().then(() => {
  Menu.setApplicationMenu(null);
  const w = new BrowserWindow({ width: 1600, height: 900, backgroundColor: '#0a0e13', title: 'DriveCast TV', autoHideMenuBar: true,
    webPreferences: { webSecurity: false, allowRunningInsecureContent: true } });
  w.webContents.on('before-input-event', (e, i) => { if (i.type === 'keyDown' && i.key === 'F11') { w.setFullScreen(!w.isFullScreen()); e.preventDefault(); } });
  w.webContents.setWindowOpenHandler(({ url }) => { require('electron').shell.openExternal(url); return { action: 'deny' }; });
  w.loadURL(URL + '?desk=1');
});
app.on('window-all-closed', () => app.quit());
