# Live data: prayer times, the weather, the dollar

Three numbers on the home screen, and the same three answered by voice. All of
them are fetched on the phone from their own source; nothing is guessed and
nothing is asked of the model.

## Sources

| Item | Source | Request | Notes |
| --- | --- | --- | --- |
| Prayer times | Aladhan API | `https://api.aladhan.com/v1/timingsByCity?city=Cairo&country=Egypt&method=5` | Method 5 is the **Egyptian General Authority of Survey**, which is the calculation Egyptian mosques use. The API answers in `Africa/Cairo` time and names the date it answered for. |
| Weather | Open-Meteo | `https://api.open-meteo.com/v1/forecast?latitude=30.0444&longitude=31.2357&current=temperature_2m,apparent_temperature,weather_code&daily=temperature_2m_max,temperature_2m_min&timezone=Africa%2FCairo` | Cairo's coordinates, no key. The weather code is WMO and is translated to Egyptian Arabic in `LiveData.weatherText`. |
| The dollar | open.er-api.com | `https://open.er-api.com/v6/latest/USD` | Free, no key. The app reads `rates.EGP` and keeps the source's own "last updated" stamp. |

Verified from the machine this was built on, 23 December 2026:

```
prayers: Fajr 05:15, Sunrise 06:48, Dhuhr 11:54, Asr 14:42, Maghrib 17:00, Isha 18:24
         (method: Egyptian General Authority of Survey, tz Africa/Cairo)
weather: current temperature and code for 30.02866, 31.219194 (Cairo)
dollar:  1 USD = 53.82674 EGP, updated Wed, 23 Dec 2026 00:02:31 +0000
```

## On the screen

One strip under the telemetry line, three items at most:

```
الظهر 11:54     22° غيوم متفرقة     $ 53.8
```

The prayer item is the **next** prayer after now, not the first of the day.
While a source has never answered the strip stays empty rather than showing a
placeholder.

## By voice

These are answered by the app itself, before the model, so the number he hears
is the number on the screen:

- "مواعيد الصلاة" / "امتى المغرب" -> all five times plus the next one.
- "الجو عامل ايه" / "الطقس" / "الحرارة كام" -> now, the condition, and the day's
  low and high.
- "سعر الدولار" / "الدولار كام" -> the EGP rate.

If a source cannot be reached and there is no earlier answer, the reply says so
("مش قادر أجيب الجو دلوقتي") instead of inventing a number. If an earlier answer
exists, it is used and the strip keeps showing it.

## Freshness

- Fetched when the app comes to the front, then every 20 minutes while it is
  visible.
- Cached in the app's preferences, so a cold start shows the last answer
  immediately and replaces it when the fetch lands.
- A failed fetch keeps the previous value; it never blanks the screen.

## Limits

- Aladhan and Open-Meteo are free public services with no key and no guarantee.
  If either changes its shape, `LiveData` returns the cached value and the
  feature degrades to stale-but-labelled numbers rather than breaking the app.
- The dollar rate is the open market rate from `open.er-api.com`, not the
  Central Bank of Egypt's official rate. They are close but not identical.
- Prayer times are calculated for Cairo; the app does not use the phone's own
  location, so travelling means asking for a different city later.
