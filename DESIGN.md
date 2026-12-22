# Design system (starting point)

Font: Plus Jakarta Sans (bundle it in the app). Big reading 72sp/800, title 26sp/800, body 15sp, minimum 12sp.

| Token | Value | Use |
|---|---|---|
| ink | #14213D | text, selected state |
| surface | #F0F2FA | background |
| inRange | #0B6B6A | in range, primary |
| low | #B4232F | below target, urgent |
| high | #A35200 | above target |
| bolus | #C25400 | rapid insulin |
| basal | #2456C4 | basal insulin |

- Signature element: a full-width colored header with the large reading and a range bar with a position marker.
- Rounded containers 20dp, pill buttons at least 52dp high.
- Rapid and basal pens always carry a text label, not only a color (their names are similar).
- Provide dark theme, font scaling to 200%, TalkBack labels.

Screens: Home, Log insulin, Low glucose, History, Viewer, Connect meter.
