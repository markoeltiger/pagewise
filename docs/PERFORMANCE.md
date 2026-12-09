# Performance and stability (PW-044)

What is measured, how, and what still needs a device.

## Artifact size

Measured from the CI artifacts of the build that produced `23605f7`
(`pagewise-android-apk`, `pagewise-mac-dmg`, `pagewise-web`):

| Artifact | Size | Exact |
| --- | --- | --- |
| Android debug APK | 26.59 MiB | 27,886,875 bytes |
| macOS DMG | 71.09 MiB | 74,548,107 bytes |
| Web distribution (zip) | 4.81 MiB | 5,044,521 bytes |

The DMG carries a trimmed JVM runtime, which is why it is the largest artifact.
The Android APK is a debug build: a release build with R8 will be smaller, and
that number is worth recording when a signed build exists. The web distribution
is the Wasm module, its JS glue and the app's resources.

## Large documents

`PdfBoxEngineTest.largeDocumentOpensAndWorksWithoutPathologicalSlowdown` builds a
300-page PDF at test time, opens it, extracts the text layer of the middle page,
renders that page to PNG, and prints the timings:

```
Pagewise perf: 300 pages, open <n>ms, spans <n>ms, render <n>ms
```

The budgets (5s open, 3s text layer for one page, 10s render) are deliberately
loose. The point is to catch a pathological regression, such as a full-document
scan per page, without turning a shared CI runner into a flaky benchmark. Read
the printed line in the `pdf:jvmTest` log for the real numbers of a given build.

## Startup

`StartupTiming` marks the launch in each platform entry point and reports two
moments to stdout:

```
Pagewise startup: shell composed at <n>ms
Pagewise startup: library loaded at <n>ms
```

- Desktop: the numbers appear in the launcher's console output.
- Web: they appear in the browser console.
- Android: `println` goes to logcat.

`shell composed` measures the time from process start to the first frame of the
app shell. `library loaded` measures to the first real library list, which is
the moment the user can act. Both include Koin graph construction, the sync
session restore and the first database read, because those happen on the way.

First numbers, from the desktop app in the CI screenshot job (Xvfb, software
rendering, so an upper bound rather than a device figure): shell composed at
1444ms, library loaded at 1752ms. The seeded launch that imports a PDF before
composing reports 3386ms to the shell, because the import runs first.

## Reader memory

The reader keeps at most five rendered pages alive (the visible page plus two
either side) and caps the render scale at 3x, so a zoomed page pans over an
existing bitmap instead of allocating a bigger one. Pages are evicted as the
viewport moves. On Android the app also requests a large heap, since a single
3x A4 bitmap is already several megabytes.

## Sync load

The outbox is a durable queue; uploads and downloads run on a 10 second cadence
while a session exists. There is no automated load test yet: the sync tests
cover ordering, retry and conflict behaviour with a fake transport, not
throughput.

## What still needs a device or a person

- Memory profiling on Android with a large, image-heavy PDF (Android Studio
  profiler or `dumpsys meminfo`), and on macOS with Instruments.
- Real reader responsiveness: scroll and zoom frame times on a mid-range
  Android device.
- Sync load against a real project: several thousand rows, a slow network, and
  the behaviour when the app is backgrounded mid-flush.
- Startup numbers on real hardware. The CI screenshot job boots the packaged
  desktop app under Xvfb and screenshots it; that is a rendering smoke check on a
  software renderer, not a device measurement.
- Release-size numbers from a signed build with R8 enabled.
