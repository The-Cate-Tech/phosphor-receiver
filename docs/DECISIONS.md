# Phosphor Receiver: Decisions

Numbered, never renumbered. "Dennis" marks what Dennis Godowsky decided on 2026-12-31; the rest is Claude's. Decisions about the connection itself are in [Phosphor Remote's DECISIONS.md](https://github.com/The-Cate-Tech/phosphor-remote/blob/main/DECISIONS.md).

### D1. Its own app and repository (Dennis)

Not part of Phosphor Link, which talks to Phosphor Local AI. App ID `org.catetech.phosphor.receiver`. Android only, as a signed APK; RPM and the other Linux packages don't apply.

### D2. Open foldables first, the Pixel 10 Pro Fold as the target (Dennis)

Opened, its screen is nearly square. A PC's picture fills the width and leaves almost half the screen free. That half holds a trackpad and the buttons.

### D3. Nothing covers the picture (Dennis asked for the buttons beside it)

`ui/Arrange.kt` is plain arithmetic, so a test can go through more than 18,000 combinations of screen size, monitor shape and options, and fail if anything overlaps. Phones are longer than a PC's picture, so held sideways the strips left and right cost nothing. Where space is short, the picture gives way and the buttons keep their size.

### D4. Like a mouse

Left button, wheel, right button, in that order. Held sideways, the clicks are under the right thumb and the scroll arrows under the left. Left-handed people can swap them.

### D5. Touching only moves the pointer (Dennis)

It moves like on a trackpad, from where it is: exact, and no finger on top of the target. Tapping to click and a pointer that jumps to the finger are settings.

### D6. The phone draws the pointer

The PC sends its shape and place beside the picture. While a finger moves, the phone draws it where the finger put it, without waiting for the PC.

### D7. Android's own decoder and TLS

Nothing of ours in native code, and no library for video or encryption: MediaCodec, and Android's TLS with a key from the Keystore.

### D8. Leaving the app disconnects

No service runs on in the background. Coming back connects again by itself. That costs a second and is worth it: nobody forgets an open PC in their pocket.

### D9. No links that open it

Phosphor Link pairs when its link is opened. Here a web page could talk you into it, so there's only scanning and typing.

### D10. TextureView instead of SurfaceView

It may cost one picture of delay. It can be zoomed and clipped cleanly and keeps its content while the phone is folded.
