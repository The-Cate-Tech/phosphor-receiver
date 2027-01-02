// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * No computer's own name in the repository (the suite's rule of 2027-01-01).
 *
 * Not the name a network gave a machine, not an account's prompt, not a home folder: not in a
 * file, and not in who a commit says made it. This test can't know the real names, and must
 * not: written here they would be public. So it holds every file to made-up ones. A prompt, a
 * home folder, a tailnet name, a tailnet address or a name that carries an address is either
 * one of those below, or the test fails and says where. Pictures aren't read; they are looked
 * at by eye (docs/TESTING.md says when).
 *
 * Adding a name to a list below is saying "I made this one up". Don't add one you read off a
 * screen.
 */
class NoLocalNamesTest {
    private val tailnets = setOf("tail1234")
    private val accounts = setOf("alex", "you", "user")
    private val promptHosts = setOf("desktop", "workstation", "laptop", "this-computer")
    /** Tailnet addresses (100.64.0.0/10): the range's two ends and two invented ones */
    private val tailnetAddresses = setOf("100.64.0.0", "100.127.255.255", "100.101.102.103", "100.101.102.104")
    /** Other people's text, kept as they wrote it, and this file, whose examples of what is
     *  caught would otherwise catch themselves */
    private val notOurs = listOf("LICENSE", "app/src/main/assets/licenses/", "app/src/main/java/com/termux/", "gradlew", "app/src/test/java/org/catetech/phosphor/receiver/NoLocalNamesTest.kt")

    private val tsNet = Regex("""\b[A-Za-z0-9-]+\.([A-Za-z0-9-]+)\.ts\.net\b""")
    private val prompt = Regex("""(?<![\w.@/-])([a-z_][a-z0-9_.-]{0,31})@([A-Za-z0-9][A-Za-z0-9.-]{0,62}):[~/]""")
    private val home = Regex("""/home/([A-Za-z0-9_.-]+)/""")
    private val carriesV6 = Regex("""\b[a-z]{1,8}-((?:[0-9a-f]{1,4}-){5,7}[0-9a-f]{1,4})\b""", RegexOption.IGNORE_CASE)
    private val carriesV4 = Regex("""\b(?:ip|c|pool|static|dyn|dhcp|host|cpe|syn)-((?:\d{1,3}-){3}\d{1,3})\b""", RegexOption.IGNORE_CASE)
    private val tailnetAddress = Regex("""(?<![\d.])100\.(?:6[4-9]|[7-9]\d|1[01]\d|12[0-7])\.\d{1,3}\.\d{1,3}(?![\d.])""")

    private fun problems(t: String): List<String> {
        val bad = mutableListOf<String>()
        for (m in tsNet.findAll(t)) if (m.groupValues[1] !in tailnets) bad += "a tailnet name that isn't the made-up one: ${m.value}"
        for (m in prompt.findAll(t)) if (m.groupValues[1] !in accounts || m.groupValues[2] !in promptHosts) bad += "a terminal prompt with an account or computer that isn't made up: ${m.groupValues[1]}@${m.groupValues[2]}"
        for (m in home.findAll(t)) if (m.groupValues[1] !in accounts) bad += "a home folder that isn't a made-up account's: ${m.value}"
        for (m in carriesV6.findAll(t)) if (!m.groupValues[1].lowercase().startsWith("2001-0db8-")) bad += "a computer's name that carries a real-looking address (use 2001-0db8-...): ${m.value}"
        for (m in carriesV4.findAll(t)) if (listOf("192-0-2-", "198-51-100-", "203-0-113-").none { m.groupValues[1].startsWith(it) }) bad += "a computer's name that carries a real-looking address (use 192-0-2-...): ${m.value}"
        for (m in tailnetAddress.findAll(t)) if (m.value !in tailnetAddresses) bad += "a tailnet address that isn't one of the made-up ones: ${m.value}"
        return bad
    }

    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }

    private fun git(vararg a: String): String? = runCatching {
        // In a container the folder often belongs to somebody else; that's no reason not to look.
        val p = ProcessBuilder(listOf("git", "-c", "safe.directory=*") + a).directory(root).start()
        val out = String(p.inputStream.readBytes(), Charsets.ISO_8859_1)
        if (p.waitFor(60, TimeUnit.SECONDS) && p.exitValue() == 0) out else null
    }.getOrNull()

    @Test fun every_file_names_only_made_up_computers_and_accounts() {
        val list = git("ls-files", "-z")
        assumeTrue("not a git checkout: the files are checked where they are pushed from", list != null)
        val found = mutableListOf<String>()
        for (p in list!!.split('\u0000').filter { it.isNotEmpty() && notOurs.none(it::startsWith) }) {
            val data = runCatching { File(root, p).readBytes() }.getOrNull() ?: continue
            // A picture: looked at by eye.
            if (data.take(4000).any { it == 0.toByte() }) continue
            found += problems(data.toString(Charsets.ISO_8859_1)).map { "$p: $it" }
        }
        assertTrue(found.take(20).joinToString("\n") + "\nUse a made-up name from NoLocalNamesTest.kt, never one read off a screen.", found.isEmpty())
    }

    @Test fun the_check_tells_a_pasted_name_from_a_made_up_one() {
        val cases = listOf(
            "ssh pc.tail9f3c21.ts.net" to true,
            "dana@greybox:~/Downloads\$ adb install app.apk" to true,
            "File \"/home/dana/Android/Sdk/x\"" to true,
            "gethostname -> syn-2600-1700-1a2b-3c4d-0000-0000-0000-00ff" to true,
            "from ip-172-31-4-9.ec2.internal" to true,
            "tailscale ip -> 100.87.12.4" to true,
            "alex@greybox:/etc\$ ls" to true,
            "ssh desktop.tail1234.ts.net; alex@desktop:~\$ ls; syn-2001-0db8-0000-0000-0000-0000-0000-0001" to false,
            "you@this-computer:~\$ phosphor-remote pair   /home/you/keys/   100.101.102.103" to false,
            "git clone git@github.com:The-Cate-Tech/phosphor-receiver.git  https://me:pw@host.org/x" to false,
            "version 1.2.3-4-5-6-7-8, sha 0a1b2c3d, mailto:someone@example.org, 100.64.0.0/10, 100.1.2.3, 1100.70.1.1" to false,
        )
        for ((t, caught) in cases) assertEquals("$t: ${problems(t)}", caught, problems(t).isNotEmpty())
    }

    /** git's own guess for a missing name is ACCOUNT@COMPUTER. Looks at what this checkout holds;
     *  scripts/tag-release.sh checks the tag before it is made. */
    @Test fun commits_here_say_who_made_them_without_a_computers_name() {
        val log = git("log", "-200", "--format=%ae%n%ce")
        assumeTrue("not a git checkout", log != null)
        val local = Regex("""@([^.@]+|.*\.(lan|local|localdomain|internal|home|home\.arpa|ts\.net))$""", RegexOption.IGNORE_CASE)
        assertTrue("a commit here names a computer in its address", log!!.split(Regex("\\s+")).none { local.containsMatchIn(it) })
    }
}
