# Memory, and the face

## Memory

JARVIS keeps two things on the phone:

1. **Facts he asked it to keep.** "افتكر إن معايا امتحان الأسبوع الجاي" stores
   that sentence. Up to 40, newest first, duplicates ignored.
2. **The last six turns.** Each question and the reply it got, trimmed, so the
   next question is not asked cold.

Both live in the app's own preferences (`jarvis_memory`). Nothing is uploaded
anywhere except inside the request itself: every turn to the brain carries a
short block, capped at eight facts and three turns, that looks like this:

```
(ذاكرة جارفيس عن المستخدم، استخدمها لو ليها علاقة بالسؤال ومتقولهاش من غير ما تسأل:
 حاجات قالها قبل كده: معايا امتحان الأسبوع الجاي | بشتغل في مول سيتي ستارز.
 آخر كلام بينكم: س: الجو عامل ايه ج: القاهرة دلوقتي 22 درجة…)
```

A fresh install sends exactly what it sent before: the block is empty when
there is nothing remembered.

### By voice

- **"افتكر إن ..."** (or "احفظ إن", "خد بالك إن", "متنساش إن") -> saved, and it
  says so back.
- **"إنت فاكر إيه"** -> the facts it holds, with the date each was kept.
- **"انسى حاجة معينة"** -> drops the facts containing that phrase.
- **"امسح ذاكرتك"** -> drops every fact and the conversation history.

There is no screen for memory yet; the voice is the interface.

### What it is not

- It is not a database and it does not grow by itself: it remembers what he told
  it to remember, plus the last few turns. It does not quietly harvest things he
  did not ask it to keep.
- It is per install. Uninstalling the app forgets everything, and a new phone
  starts empty.
- The facts are sent to the brain inside each request, so they leave the phone
  exactly as the question does. If that matters for something sensitive, "امسح
  ذاكرتك" is the way out.

## The face

The arc reactor has a face inside it: two eyes and a mouth. It is drawn, not
loaded, so it costs nothing and works at any size.

- **Listening**: the eyes narrow and brighten, and it says "قول يا مهند، سامعك".
- **Thinking**: the eyes open and lift, and it says "ثانية واحدة، بفكر".
- **Speaking**: the eyes go gold and the mouth opens and closes with the voice
  waveform.
- **Waiting**: the eyes soften, and it says "مستني أمرك يا مهند".

The eyes blink on the HUD's existing blink animation, so it reads as alive
rather than as a lamp. The Iron Man HUD stays: the face is inside the reactor,
not instead of it.
