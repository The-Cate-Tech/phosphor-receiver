# Terminal emulation, from Termux

These files are not Phosphor Receiver's own. They are the part of a terminal that understands
what a program prints (colours, cursor movement, the alternate screen that tmux and editors
use) and the part that draws it.

- From: https://github.com/termux/termux-app, tag `v0.118.3`
  (commit `5b657c6adf4304e5198951ce815fe0205dcac29c`), its `terminal-emulator` and
  `terminal-view` libraries. These come from Jack Palevich's Terminal Emulator for Android.
- Licence: Termux's `LICENSE.md` names these two libraries as the Apache License 2.0 part of a
  repository that is otherwise GPLv3 only. Nothing of that rest is used here. Both licences
  allow this code to be part of a GPL-3.0 app; their texts are in the app under Settings,
  Licences.
- Taken: `terminal/` KeyHandler, Logger, TerminalBuffer, TerminalColorScheme, TerminalColors,
  TerminalEmulator, TerminalOutput, TerminalRow, TerminalSessionClient, TextStyle, WcWidth;
  `view/` TerminalRenderer.
- Left out: TerminalSession, JNI and the C code (they start a program on the phone itself;
  Receiver's terminal is on the PC, at the other end of an SSH connection), ByteQueue, and
  Termux's own view, selection handles and gestures (Receiver has its own view,
  `org.catetech.phosphor.receiver.term.TermView`).
- Changed, and marked where: `TerminalSessionClient` lost the callbacks that took a
  `TerminalSession`; `TerminalRenderer` got one more getter. Nothing else.

To take a newer version: replace the files from the same paths upstream and make the two
changes again.
