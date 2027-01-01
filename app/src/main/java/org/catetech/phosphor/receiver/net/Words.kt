// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Dennis Walter Godowsky
package org.catetech.phosphor.receiver.net

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Six words that stand for a key, for two people to compare. The same as in Phosphor Remote
 *  and Phosphor Share (crates/device-trust/src/words.rs); the list never changes. Slow on
 *  purpose: not for the main thread. */
object Words {
    fun of(fp: Fp): String {
        val m = Mac.getInstance("HmacSHA256").apply { init(SecretKeySpec(fp.bytes, "HmacSHA256")) }
        // PBKDF2 with 200,000 rounds; one block is enough for six bytes
        m.update("phosphor device words 1".toByteArray())
        var u = m.doFinal(byteArrayOf(0, 0, 0, 1))
        val o = u.copyOf()
        repeat(199_999) {
            u = m.doFinal(u)
            for (i in 0 until 6) o[i] = (o[i].toInt() xor u[i].toInt()).toByte()
        }
        return (0 until 6).joinToString("-") { LIST[o[it].toInt() and 0xff] }
    }

    private val LIST = ("" +
        "acorn actor album almond amber anchor angel apple apron arrow atlas autumn " +
        "bacon badge bagel baker bamboo banana banjo barrel basket beacon beaver bishop " +
        "blanket blossom bonfire bottle bridge bronze bucket butter button cabin cactus camel " +
        "camera candle canoe canyon carpet carrot castle cedar cello chapel cheese cherry " +
        "chimney cinema circle citrus clover cobalt coffee comet copper coral cotton cousin " +
        "cradle crayon cricket crystal daisy dancer denim dentist desert diamond dinner dolphin " +
        "donkey dragon drummer eagle echo elbow ember emerald engine falcon farmer feather " +
        "fiddle finger flame flute forest fossil fountain galaxy garden garlic gentle ginger " +
        "giraffe glacier glove goblet golden granite guitar hammer harbor harvest hazel helmet " +
        "hermit hexagon hickory honey horizon hotel iceberg igloo indigo insect island ivory " +
        "jacket jaguar jasmine jelly jewel jigsaw journal jungle kettle keyhole kitchen kitten " +
        "koala ladder lagoon lantern laundry lemon leopard library lilac lizard lobster lotus " +
        "lumber magnet mango maple marble market meadow melon mirror mitten monkey mosaic " +
        "mountain muffin museum mustard napkin nectar needle nickel noodle north nutmeg oasis " +
        "ocean olive onion opera orange orchard otter oyster paddle palace panda parrot " +
        "pasta peanut pebble pencil penguin pepper piano pickle pigeon pillow pirate planet " +
        "plaza pocket pony popcorn prairie pretzel pumpkin puzzle quarry quilt rabbit radish " +
        "raven ribbon river robin rocket saddle saffron salmon sandal scarf season shadow " +
        "shovel silver sketch slipper snow sparrow spider spiral sunset tablet teapot temple " +
        "thimble thunder ticket tiger timber tomato trumpet tulip tunnel turtle umbrella valley " +
        "vanilla velvet village violin waffle wagon walnut walrus willow window winter wizard " +
        "yellow yogurt zebra zipper").split(" ")
}
