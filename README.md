# Staffless

An Android tablet app that turns AI-converted violin sheet music into readable, colour-coded finger-and-string charts, with no staff notation.

## How it works

1. In the app, tap **+** → **Copy AI prompt** and pick what to capture (Melody by default).
2. Give that prompt to any chat AI, with a photo of the sheet music.
3. Copy the AI's text chart, then tap **+** → **Paste chart**. Staffless checks it and lays it out.

Each note is a pill coloured by string (G, D, A, E), showing the finger number and lasting as long as the note. Tap any note or mark to see what it means.

## Recorder

The microphone button in the library opens the recorder. Record from the **Microphone**, from **This device** (only what the tablet plays, with no room noise; Android asks to share the screen, because that is how it lets apps hear device sound), or **Both**. Then edit the take: cut, silence, keep only part, fade, keep the violin's range (cuts rumble and hiss), make it louder, or learn a background noise from a quiet stretch and reduce it. Recordings are WAV files you can share.

## Build

Android Studio, or:

```
./gradlew assembleRelease
```
