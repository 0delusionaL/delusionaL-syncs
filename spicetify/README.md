# delusional_sync_searcher

Spicetify-расширение для мода Delusional Sync (Minecraft). Отдаёт моду по `ws://127.0.0.1:24850`:
текущий трек (ID, название, исполнители, обложка), позицию воспроизведения с точностью до миллисекунд,
паузу/перемотку, следующий трек и — по запросу мода — родные тексты Spotify.

## Установка

1. Скопируй `delusional_sync_searcher.js` в папку расширений Spicetify:
   - Windows: `%appdata%\spicetify\Extensions\`
   - Linux / macOS: `~/.config/spicetify/Extensions/`
2. Выполни:
   ```
   spicetify config extensions delusional_sync_searcher.js
   spicetify apply
   ```
3. Запусти Minecraft с модом — в Spotify появится уведомление «Delusional Sync: подключено к Minecraft».

Порт меняется в меню профиля Spotify → «Delusional Sync: порт моста» (должен совпадать с портом в настройках мода).
