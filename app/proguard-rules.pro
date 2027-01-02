# SPDX-License-Identifier: GPL-3.0-or-later
# JSch finds its ciphers, key exchanges and signatures by their class names, at the moment it
# needs them. Whatever isn't kept by name here would be missing only on a real connection.
-keep class com.jcraft.jsch.** { *; }
# Parts of JSch for things this app doesn't use and doesn't carry: other crypto libraries,
# Unix sockets for agents, Kerberos, logging frameworks.
-dontwarn org.bouncycastle.**
-dontwarn com.sun.jna.**
-dontwarn org.newsclub.net.unix.**
-dontwarn org.ietf.jgss.**
-dontwarn org.apache.logging.log4j.**
-dontwarn org.slf4j.**
-dontwarn java.lang.ProcessHandle
# The terminal emulation (Termux's) is plain Java and needs nothing kept.
