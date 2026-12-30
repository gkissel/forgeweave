#!/usr/bin/env python3
"""Draws the marks of every modifier that Tinkers' Construct 1.12 has no overlay for.

Three sets come out of the tables below, all of them original Forgeweave art, so nothing here needs a
NOTICE.md row and nothing goes into the Legacy pack:

* `textures/tools/mods/<tool>_<modifier>.png`, 16x16: a small mark on each tool, armor or shield icon.
* `textures/models/armor/mods/<piece>_<modifier>.png`, 64x32: the same modifier on the worn piece.
* `textures/models/armor/modifier_marks_layer_{1,2}.png`: the empty sheet a worn piece falls back to.

The overlays that 1.12 does have come from scripts/derive_modifier_overlays.py.

Rules the tables keep, checked by ModifierMarksTest: no two marks of one item share a pixel, unless one of
the modifiers replaces the other and so never sits next to it (ModifierReplacement), and a mark
that changes color with the level uses the same pixels at every level. On bows a mark stays on pixels
that all the draw stages share, so it needs no staged copies.

Usage: python3 scripts/generate_modifier_marks.py
"""
from pathlib import Path

from PIL import Image

TEXTURES = Path(__file__).resolve().parent.parent / "src/main/resources/assets/forgeweave/textures"
ICONS = TEXTURES / "tools/mods"
WORN_SHEETS = TEXTURES / "models/armor"

# Each modifier's colors, light to dark in most rows.
PALETTES = {
    "searing": "ffd860 ff8a1f e8481a",
    "magnetic_pull": "ff6a5e d8322a b3201c e8edf2",
    "aquadynamic": "b6f5ee 7fe6ea 2a9aa6 1d7480",
    "resonant": "29dfeb 1a96a6 0c3440",
    "far_reach": "ece0ff b38ef3 8a5fd6 6b43b5",
    "extra_slot": "fff3b0 ffd24a e0a326 a86f12",
    "surgebound": "b8ffee 2fe6b8 0f8f74",
    "veinmine": "a8f0dc 4fb8a2 2f7d70",
    "netherite": "ab8f98 5a4a51 2c2428",
    "socketed": "ffe9a8 e8c25a a87b1f 1c1420",
    "harvest_width": "f3c8ff 9a3fc8 55555c 33333a",
    "harvest_height": "f3c8ff 9a3fc8 55555c 33333a",
    "melee_protection": "a9c8ff 6fa3ff 2b62d9",
    "fire_protection": "ffc04a ff8a1f e8481a",
    "blast_protection": "c88bff 8f3cf0 2a1450",
    "projectile_protection": "ffffff 4d5560",
    "magic_protection": "ffe98a f2c230 c9961a",
    "wind_burst": "eaf7ff bfe2f7 8fc4e8",
    "loyalty": "a9ecf5 3e9bd8 1f4f9c",
    "impaling": "c9f2e2 5fa08c 2d5f52",
    "channeling": "fffbd0 f7e26b",
    "riptide": "ffffff 8fe3f0 3a8fb0",
    "haste": "ff3b30 c31212 5a0606",
    "fortification": "fbfbfb dbdbdb a0a0a0 444444",
    "plated": "e0a98c c98a6b 8f5a43",
    "toughened": "a07a68 6d4c3f 4a3129",
    "vital": "ff8f8f e02828 9c1414",
    "gilded": "fff0a0 ffd84a c98a12",
    "knockback_resistance": "b4b4c0 6a6a72 33333a",
    "rayward": "c3d0de 7b8b9e 56636f",
    "thorns": "6fa336 4f7a24 d8322a",
    "diamond": "c8fff6 35d0bc 1a8f80",
    "emerald": "a8ffc4 2fd860 0a6a22",
    "reinforced": "a884f0 5b34b0",
    "mending_moss": "b4e86a 7fc93a 4a8f1e",
    "soulbound": "eaffb0 b8d8ff ffffff",
    "deep_breath": "f6e08a e9c23a a87b12 6fb4d8",
    "guarded_gaze": "ffd060 e3831f a8560f",
    "night_vision": "fff2b0 ffd95c 3d3f8c",
    "goggles": "7fd0c8 c8f5ee a8741c e0a93c",
    "buoyant": "86b56c 5e8c4a 36562a",
    "deft": "ff6a5e d8322a 8a1010 a8741c",
    "hushed": "8fd8d2 2f7f86 123a44",
    "double_jump": "ffffff b9d0f5 7595d2",
    "slow_glide": "f4e6c2 cdb98f 8a7350",
    "elytra_flight": "e4e0f0 c9c3dd 8f88a8 6a6480",
    "creative_flight": "ffffff fff6c0 ffd84a",
    "swift": "ffffff 8fd8f0 4fa8c9",
    "springy": "f2d9a8 c9a26a 8c6a3a",
    "high_step": "e6c878 b8923e 8c6a24",
    "soft_landing": "ffffff d5dce4 aeb8c4",
    "tidewalker": "ffd2bf ff9a7a e07a5f",
    "water_walking": "7fcf6a 4fa05a 2c6b3a 6fb4d8",
}

# The Knowledge of the Ages ring goes from yellow to green. Level 2 is halfway between the two.
KNOWLEDGE_1 = "e8c25a ffe9a8 c79a34 a87b1f 8a6215 fffbe0"
KNOWLEDGE_3 = "5fbf2e b4f07a 3f9a1c 2c7a14 1d5c0e f2ffdc"


# Marks on the tool sprites. A pixel is xyc: column and row in hex, then the palette index.
TOOLS = """
pickaxe
  searing: 822 921 910 a21 b22
  magnetic_pull: 863 961 a60 b62 b73
  aquadynamic: 980 991 892 a93
  resonant: e62 e70 e81 e92
  far_reach: 523 531 430 eb2 ea1 ec0
  extra_slot: 2e0 3e2 1e1 2f3
  surgebound: 5a2 4b1 3c0 2d1
  veinmine: 720 621 632 da1
  netherite: e30 d40 d50 d61 c62
  socketed: 680 591 582 693
  knowledge_of_the_ages: a30 b31 c32 a41 b45 c43 a52 b53 c54
  harvest_width: 830 841 732 743 932 943 d80 c81 d72 c73 d92 c93
  harvest_height: 790 881 4c0 5b1 6a2 973 3d2
shovel
  searing: d40 d51 e41 e52
  magnetic_pull: a61 b63 a70 a81 b83
  aquadynamic: 980 991 892 a93
  resonant: 932 940 951 962
  far_reach: e10 f11 f22
  extra_slot: 2c0 2d1 3e2 2e3
  surgebound: 5a1 4b0 3c2
  veinmine: c21 d20 d31 e32
  netherite: c60 d61 b71 c71 d72
  socketed: 680 591 582 693
  knowledge_of_the_ages: a30 b31 c32 a41 b45 c43 a52 b53 c54
  harvest_width: c10 d11 b12 e23 850 861 842 973
  harvest_height: 790 881 4c0 5b1 6a2 3d2
hatchet
  searing: 720 631 621 642
  magnetic_pull: b31 c33 b40 b51 c53
  aquadynamic: a51 961 a60 b62 a73
  resonant: 652 760 871 982
  far_reach: 921 a20 a31 a42
  extra_slot: 2e0 3e1 2f2 3f3
  surgebound: 692 5a1 4b0 3c1 2d2
  veinmine: c41 d40 d51 e52
  netherite: c60 d61 c71 d72
  socketed: b70 a81 b83 c82 b92
  knowledge_of_the_ages: 730 831 932 741 845 943 752 853 954
  harvest_width: 810 821 912 550 561 453 662
  harvest_height: 790 881 4c0 5b1 6a2 973 3d2
mattock
  searing: f61 f70 f81 f92
  magnetic_pull: a61 b60 c61 a73 c73
  aquadynamic: 2e0 3e1 2f2 3f3
  resonant: 622 720 631 732
  far_reach: 751 850 950 962
  extra_slot: 0e0 1e1 0f2 1f3
  surgebound: 872 781 690 5a1 4b2
  veinmine: d50 d61 e61 e72
  netherite: b40 c41 a51 b51 c52
  socketed: d20 c31 d33 e32 d42
  knowledge_of_the_ages: 820 921 a22 831 935 a33 842 943 a44
  harvest_width: 810 711 903 d90 e91 d82 ea3
  harvest_height: 790 881 4c0 5b1 6a2 973 3d2
  fortification: 910 a11 e80 da1 fa2
kama
  searing: 910 a11 921 822
  magnetic_pull: 731 830 931 743 943
  aquadynamic: 980 991 892 a93
  resonant: d22 d30 d41 d52
  far_reach: 510 501 602 703
  extra_slot: 2e0 3e2 1e1 2f3
  surgebound: 5a2 4b1 3c0 2d1
  veinmine: 950 a51 861 962
  netherite: b50 c51 b61 a62
  socketed: 680 591 582 693
  knowledge_of_the_ages: a20 b21 c22 a31 b35 c33 a42 b43 c44
  harvest_width: 710 721 612 d60 c61 d73
  harvest_height: 790 881 4c0 5b1 6a2 973 3d2
hammer
  searing: 730 640 741 651 752
  magnetic_pull: 881 980 a81 893 a93
  aquadynamic: 2d0 3d1 2e2 3e3
  resonant: 822 830 841 852
  far_reach: a22 b21 c20 c31 c42
  extra_slot: 0e0 1e1 0f2 1f3
  surgebound: 772 681 590 4a1 3b2
  veinmine: a60 b61 971 a72
  netherite: c50 d51 c61 d61 c72 d72
  socketed: 790 6a1 7a3 8a2 7b2
  knowledge_of_the_ages: 930 a31 b32 941 a45 b43 952 a53 b54
  harvest_width: a00 a11 902 b13 e60 e71 e52 d83
  harvest_height: 780 871 4b0 5a1 692 962 3c2
excavator
  searing: a50 a61 a72 a81
  magnetic_pull: 733 831 841 753 852
  aquadynamic: 3d0 2e1 3e2 2f2 3f3
  resonant: 932 940 951 962
  far_reach: c11 d10 d21 d32
  extra_slot: 1c1 0d2 1d0 2d3 1e3
  surgebound: 682 591 4a0 3b1
  veinmine: b71 c70 c81 d82
  netherite: b50 c51 b61 c62
  socketed: 760 671 773 872 782
  knowledge_of_the_ages: a20 b21 c22 a31 b35 c33 a42 b43 c44
  harvest_width: b10 a11 b02 923 e40 e51 f42 d63
  harvest_height: 880 971 5b0 6a1 792 4c2
lumberaxe
  searing: d20 d31 e30 d42 e41
  magnetic_pull: a63 b61 b71 a83 b82
  aquadynamic: 3c0 2d1 3d2 2e2 3e3
  resonant: 822 920 a21 b22
  far_reach: b01 c00 c11 c22
  extra_slot: 5d0 6d1 5e2 6e3
  surgebound: 972 881 790 6a1 5b2
  veinmine: c40 c51 d51 d62
  netherite: 740 841 751 852
  socketed: 990 8a1 9a3 aa2 9b2
  knowledge_of_the_ages: 930 a31 b32 941 a45 b43 952 a53 b54
  harvest_width: a00 a11 902 b13 630 641 622 653
  harvest_height: 890 981 5c0 6b1 7a2 a72 4d2
scythe
  searing: 700 801 902 a01
  magnetic_pull: d41 e41 f43 d50 d61 e62 f63
  aquadynamic: 490 591 4a2 5a3
  resonant: b22 c20 c31 d32
  far_reach: a41 b40 c40 c52
  extra_slot: 3a1 2b2 3b0 4b3 3c3
  surgebound: 7a1 8a0 9a1
  veinmine: 500 601 612
  netherite: 711 621 722
  socketed: c60 b71 c73 d72 c82
  knowledge_of_the_ages: 810 911 a12 821 925 a23 832 933 a34
  harvest_width: 410 511 e20 d21 e32 c13
  harvest_height: 980 891 5b0 6a1 792 a72 4c2
vein_hammer
  searing: d50 c60 d61 e61 d71 e72
  magnetic_pull: c23 d21 d31 c43 d42
  aquadynamic: 4a0 3b1 4b2 3c2 4c3
  resonant: b50 c52 a62 b61
  far_reach: 901 a00 a11 a22
  extra_slot: 0e0 1e1 0f2 1f3
  surgebound: 681 690 6a1 6b2
  veinmine: 630 641 741 752
  netherite: 810 911 821 922
  socketed: 870 781 883 982 892
  knowledge_of_the_ages: 830 931 a32 841 945 a43 852 953 a54
broadsword
  searing: 860 770 871 971 881 982
  magnetic_pull: 4a1 5a0 6a1 4b1 6b2 4c3 6c3
  aquadynamic: 260 361 272 373
  resonant: 852 950 961 a62
  far_reach: e01 f00 f11 f22
  extra_slot: 1c0 2c1 1d2 2d3
  surgebound: 3b1 3c0 3d1
  netherite: 680 781 691 792
  socketed: 8b0 7c1 8c3 9c2 8d2
  knowledge_of_the_ages: a30 b31 c32 a41 b45 c43 a52 b53 c54
  melee_protection: 0d0 0e1 0f2
  fire_protection: d00 c11 d12
  blast_protection: 1e0 2e1 1f1 2f2
  projectile_protection: d20 e21 d31 e30
  magic_protection: 470 381 582 492
longsword
  searing: 590 691 792 891
  magnetic_pull: 3b3 4b1 4c1 3d3 4d2
  aquadynamic: 1d1 0e1 1e0 2e2 1f3
  resonant: 942 950 961 972
  far_reach: d01 e00 f00 f12
  extra_slot: 5c0 6c1 5d2 6d3
  surgebound: 2a1 3a0 4a1
  netherite: d10 e11 d21 e22
  socketed: 2b0 1c1 2c3 3c2 2d2
  knowledge_of_the_ages: a30 b31 c32 a41 b45 c43 a52 b53 c54
  melee_protection: 290 391 492
  fire_protection: c10 b21 c22
  blast_protection: 5a0 6a1 5b1 6b2
  projectile_protection: 670 771 681 780
  magic_protection: 850 761 872
rapier
  searing: 780 791 7a2 7b1
  magnetic_pull: 593 691 6a1 5b3 6b2
  aquadynamic: 5c0 6c1 5d2 6d3
  resonant: b32 c30 c41 d42
  far_reach: e01 f00 f11 f22
  extra_slot: 380 481 392 493
  surgebound: 4c2 3d1 2e0 1f1
  netherite: 870 971 881 982
  socketed: 2b0 1c1 2c3 3c2 2d2
  knowledge_of_the_ages: 940 a41 b42 951 a55 b53 962 a63 b64
  melee_protection: 860 771 682
  fire_protection: d10 c21 d22
  blast_protection: 3a1 4a0 3b2 4b1
  projectile_protection: 0d0 1d1 0e1 1e0
  magic_protection: e20 d31 e42
battlesign
  searing: 330 240 341 441 351 452
  magnetic_pull: 871 971 a73 880 891 992 a93
  aquadynamic: 8b0 9b1 8c2 9c3
  resonant: 532 540 551 562
  far_reach: b12 c11 d10 d21 d32
  extra_slot: 7d0 8d1 7e2 8e3
  surgebound: 6b1 6c0 6d1 6e2
  netherite: a30 b31 a41 b41 a52 b52
  socketed: 790 6a1 7a3 8a2 7b2
  knowledge_of_the_ages: 640 741 842 651 755 853 662 763 864
  melee_protection: 320 231 142
  fire_protection: d70 c80 d81 c91 d92
  blast_protection: 711 810 722 821
  projectile_protection: 180 281 191 290
  magic_protection: 470 381 582 492
frying_pan
  searing: 910 820 921 a21 931 a32
  magnetic_pull: 581 681 783 590 5a1 6a2 7a3
  aquadynamic: 2c0 3c1 2d2 3d3
  resonant: b52 b60 b71 b82
  far_reach: a12 b11 c10 c21 c32
  extra_slot: 1e0 2e1 1f2 2f3
  surgebound: 0d1 0e0 0f1
  netherite: 650 751 661 761 672 772
  socketed: 4a0 3b1 4b3 5b2 4c2
  knowledge_of_the_ages: 850 951 a52 861 965 a63 872 973 a74
  melee_protection: 690 791 892
  fire_protection: 540 450 551 461 562
  blast_protection: aa1 ba0 ab2 bb1
  projectile_protection: 520 621 531 630
  magic_protection: d70 c81 e82 d92
battleaxe
  searing: 630 540 641 741 651 752
  magnetic_pull: 961 a60 b61 973 b73
  aquadynamic: 4a0 5a1 4b2 5b3
  resonant: c72 d70 d81 e82
  far_reach: 802 901 a00 a11 a22
  extra_slot: 0e0 1e1 0f2 1f3
  surgebound: 1d1 2d0 3d1
  netherite: 710 811 721 821 732 832
  socketed: 680 591 693 792 6a2
  knowledge_of_the_ages: 930 a31 b32 941 a45 b43 952 a53 b54
  melee_protection: a80 b91 ca2
  fire_protection: f50 e60 f61 e71 f72
  blast_protection: 771 870 782 881
  projectile_protection: d40 e41 d51 e50
  magic_protection: b80 a91 c92 ba2
cleaver
  searing: 981 890 7a1 6b2
  magnetic_pull: 3a3 4a1 5a1 5b0 3c3 4c2 5c1
  aquadynamic: 4d0 5d1 4e2 5e3
  resonant: 870 972 782 881
  far_reach: b12 c11 d10 d21 d32
  extra_slot: 0e0 1e1 0f2 1f3
  surgebound: 1d1 2d0 3d1
  netherite: b20 c21 a31 b31 c32
  socketed: 2a0 1b1 2b3 3b2 2c2
  knowledge_of_the_ages: 940 a41 b42 951 a55 b53 962 a63 b64
  melee_protection: a20 931 842
  fire_protection: f10 e21 f22
  blast_protection: 481 580 492 591
  projectile_protection: 750 851 761 860
  magic_protection: 660 571 772 682
dagger
  searing: c40 b51 c52
  magnetic_pull: 5a0 6a1 5b3
  aquadynamic: 880 981 892 993
  resonant: 770 781 792
  far_reach: a31 b30 b41
  extra_slot: 2d0 3d1 2e2
  surgebound: 841 940 a41
  netherite: 3a0 4a1 3b1 4b2
  socketed: 580 493 591
  knowledge_of_the_ages: 850 951 a52 861 965 a63 872 973 a74
  melee_protection: 670 681 692
  fire_protection: 7a0 6b1 7b2
  blast_protection: b60 c61 b72
  projectile_protection: 4c0 5c1 4d1
  magic_protection: 2b0 2c1 3c2
scimitar
  searing: c20 b30 c31 d31 c41 d42
  magnetic_pull: 4b1 5b0 6b1 4c1 6c2 4d3 6d3
  aquadynamic: 2c0 3c1 2d2 3d3
  resonant: 762 860 771 872
  far_reach: c12 d11 e10 e21 e32
  extra_slot: 1e0 2e1 1f2 2f3
  surgebound: 0d1 0e0 0f1
  netherite: 480 581 491 592
  socketed: 390 2a1 3a3 4a2 3b2
  knowledge_of_the_ages: 730 831 932 741 845 943 752 853 954
  melee_protection: 720 631 542
  fire_protection: 550 460 561 471 572
  blast_protection: a41 b40 a52 b51
  projectile_protection: 910 a11 921 a20
  magic_protection: 780 691 7a2
katana
  searing: 670 771 872 971
  magnetic_pull: 493 591 5a1 4b3 5b2
  aquadynamic: 2c0 3c1 2d2 3d3
  resonant: 932 a30 b31 c32
  far_reach: c21 d20 e20 e32
  extra_slot: 1e0 2e1 1f2 2f3
  surgebound: 0d1 0e0 0f1
  netherite: 750 851 761 862
  socketed: 390 2a1 3a3 4a2 3b2
  knowledge_of_the_ages: 940 a41 b42 951 a55 b53 962 a63 b64
  melee_protection: e00 f01 e12
  fire_protection: d00 c11 d12
  blast_protection: 680 781 691 792
  projectile_protection: 5c0 6c1 5d1 6d0
  magic_protection: d30 c41 d52
warmace
  searing: 640 550 651 751 661 762
  magnetic_pull: 771 871 973 780 791 892 993
  aquadynamic: 3b0 4b1 3c2 4c3
  resonant: a22 b20 a31 b32
  far_reach: c42 d41 e40 e51 e62
  extra_slot: 2c1 1d2 2d0 3d3 2e3
  surgebound: 0f1 1f0 2f1
  netherite: c50 d51 c61 d62
  socketed: 590 4a1 5a3 6a2 5b2
  knowledge_of_the_ages: 940 a41 b42 951 a55 b53 962 a63 b64
  melee_protection: 580 691 7a2
  fire_protection: 710 621 722
  blast_protection: 730 831 741 842
  projectile_protection: a80 b81 a91 b90
  magic_protection: d10 c21 e22 d32
  wind_burst: 610 521 432 440 561 672 e10 f21 f42 f60 e81 d92 800 b01
glaive
  searing: 920 931 942 951
  magnetic_pull: 761 861 963 770 781 882 983
  aquadynamic: 680 591 692 5a2 6a3
  resonant: 912 a10 b11 c12
  far_reach: b02 c01 d00 d11 d22
  extra_slot: 0e0 1e1 0f2 1f3
  surgebound: 2c1 2d0 2e1
  netherite: 740 841 751 852
  socketed: 4a0 3b1 4b3 5b2 4c2
  knowledge_of_the_ages: a20 b21 c22 a31 b35 c33 a42 b43 c44
  melee_protection: 870 971 a72
  fire_protection: 660 571 672
  blast_protection: a50 b51 a61 b62
  projectile_protection: 890 991 8a1 9a0
  magic_protection: f00 e11 f22
halberd
  searing: b30 a40 b41 c41 b51 c52
  magnetic_pull: 761 861 963 770 781 882 983
  aquadynamic: 4a0 5a1 4b2 5b3
  resonant: 822 830 841 852
  far_reach: d11 e10 e21 e32
  extra_slot: 0e0 1e1 0f2 1f3
  surgebound: 1d1 2d0 3d1
  netherite: 340 441 351 452
  socketed: 680 591 693 792 6a2
  knowledge_of_the_ages: 530 631 732 541 645 743 552 653 754
  melee_protection: e00 f01 f12
  fire_protection: b70 a80 b81 a91 b92
  blast_protection: 511 610 522 621
  projectile_protection: c20 d21 c31 d30
  magic_protection: 360 271 472 382
trident
  searing: e10 d21 d32 c31
  magnetic_pull: 5b1 4c1 6b3 5c3
  aquadynamic: 3a0 4a1 3b2 4b3
  resonant: f60 e61 e71 f72
  far_reach: 800 901 a02 911
  extra_slot: 1e0 2e1 1f2 2f3
  surgebound: 1d1 2d0 3d1
  netherite: b40 c41 b51 a52
  socketed: 860 771 873 972 882
  knowledge_of_the_ages: 610 711 812 621 725 823 632 733 834
  melee_protection: d80 d91 e82
  fire_protection: 780 691 792
  blast_protection: a80 b81 a71 b72
  projectile_protection: c90 b91 ca0
  magic_protection: 590 6a1 7a2
  loyalty: 530 541 642 741
  impaling: 940 951 962 a61
  channeling: b10 c11 b21 c20
  riptide: d41 e40 d51 e52
spear
  searing: e11 e20 e31 e42
  magnetic_pull: 5b1 4c1 6b3 5c3
  aquadynamic: 3a0 4a1 3b2 4b3
  resonant: 922 a20 931 a32
  far_reach: e01 f00 f11 f22
  extra_slot: 1e0 2e1 1f2 2f3
  surgebound: 1d1 2d0 3d1
  netherite: c00 d01 c11 d12
  socketed: 860 771 873 972 882
  knowledge_of_the_ages: b20 c21 d22 b31 c35 d33 b42 c43 d44
  melee_protection: 960 a61 b62
  fire_protection: 780 691 792
  blast_protection: 940 a41 951 a52
  projectile_protection: c50 d51 c61 d60
  magic_protection: 580 591 682
shortbow
  searing: 380 290 391 491 3a1 4a2
  magnetic_pull: 823 921 931 843 942
  aquadynamic: 1b0 2b1 1c2 2c3
  resonant: 3b2 3c0 3d1 3e2
  far_reach: c21 d20 e20 e32
  extra_slot: 1d0 2d1 1e2 2e3
  surgebound: 371 470 571
  netherite: a20 b21 a31 b32
  socketed: 720 631 733 832 742
  knowledge_of_the_ages: 440 541 642 451 555 653 462 563 664
longbow
  searing: 291 2a0 2b1 3b2
  magnetic_pull: 721 820 921 733 933
  aquadynamic: 350 451 362 463
  resonant: 4c2 3d0 2e1 1f2
  far_reach: c11 d10 d21 d32
  extra_slot: 1c0 2c1 1d2 2d3
  surgebound: 471 570 671
  netherite: a20 b21 a31 b32
  socketed: 370 281 383 482 392
  knowledge_of_the_ages: 640 741 842 651 755 853 662 763 864
crossbow
  searing: 810 720 821 921 831 932
  magnetic_pull: 531 630 731 543 743
  aquadynamic: ba1 ab1 bb0 cb2 bc3
  resonant: 1a2 1b0 1c1 1d2
  far_reach: b02 c01 d00 d11 d22
  extra_slot: 250 351 262 363
  surgebound: 411 320 231 142
  netherite: 370 471 281 381 482
  socketed: 980 891 993 a92 9a2
  knowledge_of_the_ages: 550 651 752 561 665 763 572 673 774
arrow
  searing: a20 a31 a42 a51
  magnetic_pull: 853 951 961 873 972
  aquadynamic: 771 681 780 882 793
  resonant: e12 e20 e31 e42
  far_reach: a61 b60 c60 c72
  extra_slot: 2c0 3c1 2d2 3d3
  surgebound: 2b1 3b0 4b1
  netherite: c10 d11 c21 d22
  socketed: 590 4a1 5a3 6a2 5b2
  knowledge_of_the_ages: b30 c31 d32 b41 c45 d43 b52 c53 d54
  haste: 4c0 5c1 4d1 5d2
shuriken
  searing: 5a0 4b0 5b1 6b1 5c1 6c2
  magnetic_pull: 961 a60 b61 971 b72 983 b83
  aquadynamic: 460 561 472 573
  resonant: 992 a90 aa1 ba2
  far_reach: c12 d11 e10 e21 e32
  extra_slot: 1d0 2d1 1e2 2e3
  surgebound: 591 690 791
  netherite: b30 c31 a41 b41 c42
  socketed: 9a0 8b1 9b3 ab2 9c2
  knowledge_of_the_ages: 660 761 862 671 775 873 682 783 884
  haste: 630 540 641 551 652
kunai
  searing: b30 c31 c22 b42
  magnetic_pull: a30 a41 b51 a53
  aquadynamic: 830 741 842 943
  resonant: d12 e10 d21 e02
  far_reach: f10 e21 d32
  extra_slot: 0e0 1e1 0f2 1f3
  surgebound: 5a1 4b0 3c1
  netherite: 550 651 561 662
  socketed: 570 481 583 682 592
  knowledge_of_the_ages: 760 861 962 771 875 973 782 883 984
  haste: 4c0 5b1 4d1 3d2
francisca
  searing: 910 821 922 831
  magnetic_pull: 610 711 721 623
  aquadynamic: 350 361 372 383
  resonant: a02 b00 b11 a12
  far_reach: b50 b61 a72
  extra_slot: 0c0 1c1 0d2 1d3
  surgebound: 970 881 792
  netherite: 460 471 562 572
  socketed: a20 931 a33 b32 a42
  knowledge_of_the_ages: 430 531 632 441 545 643 452 553 654
  haste: 4c0 5b1 4d1 3d2
"""

# Marks on the armor and shield icons, in the same notation.
ARMOR = """
helmet
  extra_slot: 430 521 622
  surgebound: a21 b20 c32
  netherite: b70 b81 470 481
  socketed: a30 b31 a43 b42
  knowledge_of_the_ages: 720 821 922 731 835 933 742 843 944
  melee_protection: c51 c40 351 340
  fire_protection: bb2 ba0 4b2 4a0
  blast_protection: d70 d81 270 281
  projectile_protection: 970 a71 670 571
  magic_protection: ca0 cb1 3a0 3b1
  plated: b50 b62 450 462
  toughened: b90 aa2 490 5a2
  vital: 750 851 761 862
  gilded: ab1 ac2 5b1 5c2
  knockback_resistance: a80 a91 580 591
  rayward: c80 c91 380 391
  thorns: d42 d50 242 250
  diamond: 950 962 650 662
  emerald: a50 a61 550 561
  reinforced: c60 c71 360 371
  mending_moss: 530 631 541 642
  soulbound: 770 872
  deep_breath: 8b0 9b3 8c2 7b0 6b3 7c2
  guarded_gaze: 8a0 9a1 7a0 6a1
  night_vision: c00 d01 b10 c12 d12 c20 d21
  goggles: 880 981 892 993 780 681 792 693
chestplate
  extra_slot: 7e0 8e1 7f2 8f3
  surgebound: 9c2 9d1 9e0 9f1 6c2 6d1 6e0 6f1
  netherite: a40 b41 540 441
  socketed: ab0 bb1 cb1 ac1 bc3 cc2 ad1 bd2 cd2
  knowledge_of_the_ages: 3b0 4b1 5b2 3c1 4c5 5c3 3d2 4d3 5d4
  melee_protection: d20 e21 d31 e32 220 121 231 132
  fire_protection: 8b0 8c1 8d2 7b0 7c1 7d2
  blast_protection: a61 a72 561 572
  projectile_protection: d40 d51 240 251
  magic_protection: c70 c81 370 381
  plated: c50 c61 d62 d70 350 361 262 270
  toughened: b50 b61 b71 b82 450 461 471 482
  vital: 660 961 671 771 871 971 781 882
  gilded: 981 992 681 692
  knockback_resistance: a80 a92 580 592
  rayward: ae0 be1 5e0 4e1
  thorns: 942 950 a51 642 650 551
  diamond: 850 862 750 762
  emerald: 890 8a1 790 7a1
  reinforced: e40 e51 e60 140 151 160
  mending_moss: b90 c91 ba1 ca2
  soulbound: 9a0 aa1 9b2 6a0 5a1 6b2
  buoyant: c21 c32 c41 321 332 341
  elytra_flight: d80 e81 d91 e92 ea3 280 181 291 192 1a3
  creative_flight: b20 a31 b32 420 531 432
  deft: 0b0 1b0 2c1 2d2 1c3 0d3
  hushed: fb0 ec0 fc1 dd1 ed2
  double_jump: 200 111 311 d00 c11 e11
  slow_glide: 700 800 601 901 511 a11 612 912
leggings
  extra_slot: cd1 ce2 3d1 3e2
  surgebound: ba2 bb1 bc0 bd1 4a2 4b1 4c0 4d1
  netherite: a90 b91 590 491
  socketed: 9d0 ad1 9e3 ae2
  knowledge_of_the_ages: 5c0 6c1 7c2 5d1 6d5 7d3 5e2 6e3 7e4
  melee_protection: b30 b41 430 441
  fire_protection: aa0 9b1 ab2 5a0 6b1 5b2
  blast_protection: c61 c72 361 372
  projectile_protection: a20 a31 520 531
  magic_protection: 630 931 741 842
  plated: 970 a71 a82 670 571 582
  toughened: b50 b61 450 461
  vital: c20 c31 320 331
  gilded: b70 b81 c82 470 481 382
  knockback_resistance: 940 a41 640 541
  rayward: b11 b20 411 420
  thorns: c42 c50 d51 342 350 251
  diamond: 910 922 610 622
  emerald: 950 961 650 661
  reinforced: a50 a61 550 561
  mending_moss: 721 822 730 831
  soulbound: 850 861 750 761
  swift: c90 ca1 cb0 cc2 390 3a1 3b0 3c2
  springy: 980 991 9a2 680 691 6a2
boots
  extra_slot: 1c0 2c1 1d2 2d3
  surgebound: 931 940 631 640
  netherite: c70 d71 370 271
  socketed: 340 441 353 452
  knowledge_of_the_ages: b30 c31 d32 b41 c45 d43 b52 c53 d54
  melee_protection: a40 a51 540 551
  fire_protection: cc0 cd1 3c0 3d1
  blast_protection: 9b1 9c2 6b1 6c2
  projectile_protection: b80 c81 480 381
  magic_protection: a20 a31 520 531
  plated: bc0 bd1 4c0 4d1
  toughened: b90 ba1 490 4a1
  vital: a60 a71 560 571
  gilded: a81 a92 581 592
  knockback_resistance: bb0 cb1 4b0 3b1
  rayward: db0 eb1 2b0 1b1
  thorns: b62 b71 462 471
  diamond: 990 9a2 690 6a2
  emerald: aa0 ab1 5a0 5b1
  reinforced: c60 d61 360 261
  mending_moss: dc0 ec1 dd1 ed2
  soulbound: 952 961 652 661
  high_step: ca0 da1 ea2 3a0 2a1 1a2
  soft_landing: 970 981 670 681
  tidewalker: d80 c91 d92 280 391 292
  water_walking: 1e1 2e0 3e0 4e1 5e1 6e2 9e2 ae1 be1 ce0 de0 ee1 2f3 3f3 4f3 bf3 cf3 df3
heavy_helmet
  extra_slot: 7e0 8e1 7f2 8f3
  surgebound: ac2 ad1 ae0 af1 5c2 5d1 5e0 5f1
  netherite: 730 831 741 842
  socketed: bc0 cc1 dc1 bd1 cd3 dd2 be1 ce2 de2
  knowledge_of_the_ages: 2c0 3c1 4c2 2d1 3d5 4d3 2e2 3e3 4e4
  melee_protection: 810 911 a11 b12 822 710 611 511 412 722
  fire_protection: 680 980 691 792 892 991
  blast_protection: c30 d31 d42 330 231 242
  projectile_protection: ca0 da1 cb1 db0 3a0 2a1 3b1 2b0
  magic_protection: 920 a21 a32 620 521 532
  plated: a40 a51 b52 b60 540 551 452 460
  toughened: a80 a91 aa1 ab2 580 591 5a1 5b2
  vital: 770 871 781 882
  gilded: 961 a60 972 661 560 672
  knockback_resistance: b30 b42 430 442
  rayward: 800 901 700 601
  thorns: c12 b20 c21 312 420 321
  diamond: 940 952 640 652
  emerald: 8c0 9c1 8d1 9d2 7c0 6c1 7d1 6d2
  reinforced: d70 d81 d90 270 281 290
  mending_moss: c41 c50 d52 c62 d61
  soulbound: 852 861 752 761
  deep_breath: 6a1 7a0 8a0 9a1 6b2 7b1 8b1 9b2
  guarded_gaze: b92 c91 ba0 492 391 4a0
  night_vision: e00 f01 d10 e12 f12 e20 f21
  goggles: a73 b72 c73 b80 c81 573 472 373 480 381
heavy_chestplate
  extra_slot: 7c0 8c1 7d2 8d3
  surgebound: f22 f31 f40 f51 022 031 040 051
  netherite: c10 d11 c21 d22 310 211 321 222
  socketed: bd0 cd1 dd1 be1 ce3 de2 bf1 cf2 df2
  knowledge_of_the_ages: 2d0 3d1 4d2 2e1 3e5 4e3 2f2 3f3 4f4
  melee_protection: b00 c01 d01 e02 b12 400 301 201 102 412
  fire_protection: 8e0 ae0 8f1 9f2 af1 7e0 5e0 7f1 6f2 5f1
  blast_protection: a91 b90 aa2 ba1 591 490 5a2 4a1
  projectile_protection: d80 e81 d91 e90 280 181 291 190
  magic_protection: c30 d31 d42 330 231 242
  plated: b30 b41 c42 c50 430 441 342 350
  toughened: a50 a61 a71 a82 550 561 571 582
  vital: 650 951 661 761 861 961 771 872
  gilded: b70 b81 c82 470 481 382
  knockback_resistance: 9d0 ad1 9e2 6d0 5d1 6e2
  rayward: 4b0 5b1 6b2 7b0 8b1 9b0 ab2 bb1
  thorns: b52 b60 c61 452 460 361
  diamond: 990 9a2 690 6a2
  emerald: 830 931 841 942 730 631 741 642
  reinforced: d50 e50 d61 250 150 261
  mending_moss: 791 892 7a0 8a1
  soulbound: a20 b21 a32 520 421 532
  buoyant: e10 e21 e32 e41 110 121 132 141
  elytra_flight: e60 f61 e71 f72 f83 160 061 171 072 083
  creative_flight: 970 881 982 670 781 682
  deft: 0a0 1a0 2b1 2c2 1b3 0c3
  hushed: fa0 eb0 fb1 dc1 ec2
  double_jump: 391 2a0 3a1 3b1 3c2 c91 ca1 da0 cb1 cc2
  slow_glide: 700 800 601 901 511 a11 612 912
heavy_leggings
  extra_slot: d11 d22 211 222
  surgebound: e42 e51 e60 e71 142 151 160 171
  netherite: c60 d61 360 261
  socketed: 2c0 3c1 4c1 2d1 3d3 4d2 2e1 3e2 4e2
  knowledge_of_the_ages: bc0 cc1 dc2 bd1 cd5 dd3 be2 ce3 de4
  melee_protection: b40 c41 b51 c52 440 341 451 352
  fire_protection: aa0 ca0 ab1 bb2 cb1 5a0 3a0 5b1 4b2 3b1
  blast_protection: 951 a50 962 a61 651 550 662 561
  projectile_protection: b80 b91 ba0 480 491 4a0
  magic_protection: 970 a71 a82 670 571 582
  plated: d70 d81 e82 e90 270 281 182 190
  toughened: 930 941 630 641
  vital: a30 a41 530 541
  gilded: c80 c91 d92 380 391 292
  knockback_resistance: b20 b32 420 432
  rayward: b10 c11 c22 410 311 322
  thorns: b62 b70 c71 462 470 371
  diamond: 740 841 751 852
  emerald: 9c0 ac1 9d1 ad2 6c0 5c1 6d1 5d2
  reinforced: d30 d41 d50 230 241 250
  mending_moss: 711 720 822 732 831
  soulbound: 910 a11 922 610 511 622
  swift: da0 ea1 db1 eb2 2a0 1a1 2b1 1b2
  springy: 980 991 9a2 680 691 6a2
heavy_boots
  extra_slot: 5c0 6c1 5d2 6d3
  surgebound: fa2 fb1 fc0 fd1 0a2 0b1 0c0 0d1
  netherite: aa0 ba1 5a0 4a1
  socketed: 230 331 431 241 343 442 251 352 452
  knowledge_of_the_ages: b30 c31 d32 b41 c45 d43 b52 c53 d54
  melee_protection: b10 c11 d11 e12 b22 410 311 211 112 422
  fire_protection: e90 ea1 eb2 190 1a1 1b2
  blast_protection: 911 a10 922 a21 611 510 622 521
  projectile_protection: d80 d91 da0 280 291 2a0
  magic_protection: 950 961 650 661
  plated: 970 981 a82 a90 670 681 582 590
  toughened: c60 c71 360 371
  vital: a60 a71 560 571
  gilded: b81 c80 b92 481 380 492
  knockback_resistance: ab0 bb1 5b0 4b1
  rayward: dc0 ec1 ed2 2c0 1c1 1d2
  thorns: a52 b60 b71 552 460 471
  diamond: c90 ca2 390 3a2
  emerald: d60 d71 260 271
  reinforced: 990 9a1 690 6a1
  mending_moss: 9b1 9c0 ac2 9d2 ad1
  soulbound: 930 a31 942 630 531 642
  high_step: bd0 cd1 dd2 4d0 3d1 2d2
  soft_landing: e21 f20 e30 f32 121 020 130 032
  tidewalker: cb0 bc1 cc2 3b0 4c1 3c2
  water_walking: 1e1 2e0 3e0 4e1 5e1 6e2 9e2 ae1 be1 ce0 de0 ee1 2f3 3f3 4f3 bf3 cf3 df3
shield
  extra_slot: 7a0 8a1 7b2 8b3
  surgebound: aa2 ab1 ac0 ad1 5a2 5b1 5c0 5d1
  netherite: c40 d41 c51 d52 340 241 351 252
  melee_protection: b30 c31 d31 e32 b42 430 331 231 132 442
  fire_protection: c10 e10 c21 d22 e21 310 110 321 222 121
  blast_protection: 971 a70 982 a81 671 570 682 581
  projectile_protection: ca0 da1 cb1 db0 3a0 2a1 3b1 2b0
  magic_protection: 7d0 8d1 6e1 9e2 7f1 8f2
  thorns: 962 871 880 662 771 780
  diamond: 650 751 851 952 761 862
  emerald: d70 e71 d81 e82 270 171 281 182
  reinforced: 910 921 930 610 621 630
  mending_moss: 721 730 832 742 841
  soulbound: b70 c71 b82 470 371 482
"""

# Marks on the worn armor sheets, 64x32. A pixel is x,y,c in decimal. Leggings sit on the
# layer_2 sheet, everything else on layer_1. A mark that shows on two faces lists both.
WORN = """
helmet
  extra_slot: 14,0,0 15,0,1 14,1,2 15,1,3
  surgebound: 15,8,2 15,9,1 15,10,0 15,11,1 8,8,2 8,9,1 8,10,0 8,11,1 24,8,2 24,9,1 24,10,0 24,11,1 31,8,2 31,9,1 31,10,0 31,11,1
  netherite: 0,10,0 1,10,1 0,11,1 1,11,2 23,10,0 22,10,1 23,11,1 22,11,2
  socketed: 0,8,0 1,8,1 0,9,3 1,9,2 23,8,0 22,8,1 23,9,3 22,9,2
  knowledge_of_the_ages: 4,8,0 5,8,1 6,8,2 4,9,1 5,9,5 6,9,3 4,10,2 5,10,3 6,10,4 19,8,0 18,8,1 17,8,2 19,9,1 18,9,5 17,9,3 19,10,2 18,10,3 17,10,4
  melee_protection: 5,11,0 6,11,1 5,12,1 6,12,2 18,11,0 17,11,1 18,12,1 17,12,2
  fire_protection: 10,5,0 13,5,0 10,6,1 11,6,2 12,6,2 13,6,1
  blast_protection: 14,3,1 15,3,0 14,4,2 15,4,1 9,3,1 8,3,0 9,4,2 8,4,1
  projectile_protection: 3,8,0 3,9,1 3,10,0 20,8,0 20,9,1 20,10,0
  magic_protection: 14,5,0 15,5,1 15,6,2 9,5,0 8,5,1 8,6,2
  plated: 12,1,0 12,2,1 13,2,2 13,3,0 11,1,0 11,2,1 10,2,2 10,3,0
  toughened: 7,9,0 7,10,1 7,11,1 7,12,2 16,9,0 16,10,1 16,11,1 16,12,2
  vital: 11,10,0 12,10,1 11,11,1 12,11,2 28,10,0 27,10,1 28,11,1 27,11,2
  gilded: 4,12,0 4,13,1 5,13,2 19,12,0 19,13,1 18,13,2
  knockback_resistance: 10,4,0 11,4,1 12,4,1 13,4,0 11,5,1 12,5,2
  rayward: 8,7,0 9,7,1 10,7,2 11,7,0 12,7,1 13,7,0 14,7,2 15,7,1
  thorns: 13,9,2 13,10,1 10,9,2 10,10,1 26,9,2 26,10,1 29,9,2 29,10,1
  diamond: 10,8,0 11,8,1 12,8,1 13,8,2 11,9,1 12,9,2 29,8,0 28,8,1 27,8,1 26,8,2 28,9,1 27,9,2
  emerald: 2,11,0 3,11,1 2,12,1 3,12,1 2,13,1 3,13,2 21,11,0 20,11,1 21,12,1 20,12,1 21,13,1 20,13,2
  reinforced: 14,8,0 14,9,1 14,10,0 9,8,0 9,9,1 9,10,0 25,8,0 25,9,1 25,10,0 30,8,0 30,9,1 30,10,0
  mending_moss: 8,0,1 8,1,0 9,1,2 8,2,2 9,2,1
  soulbound: 0,12,0 1,12,1 0,13,2 1,13,0 23,12,0 22,12,1 23,13,2 22,13,0
  deep_breath: 10,14,1 11,14,0 12,14,0 13,14,1 11,15,2 12,15,2 10,15,3 13,15,3
  guarded_gaze: 9,11,1 10,11,0 13,11,0 14,11,1
  night_vision: 8,12,0 8,13,1 15,12,0 15,13,1 26,12,2 27,12,0 28,12,0 29,12,2 26,13,0 27,13,1 28,13,2 29,13,2 26,14,2 27,14,0 28,14,0 29,14,2
  goggles: 9,12,0 10,12,1 13,12,0 14,12,1 9,13,2 10,13,3 13,13,2 14,13,3
chestplate
  extra_slot: 46,25,0 47,25,1 46,26,2 47,26,3 53,25,0 52,25,1 53,26,2 52,26,3
  surgebound: 41,23,2 41,24,1 41,25,0 41,26,1
  netherite: 40,20,0 41,20,1 40,21,1 41,21,2
  socketed: 20,20,0 21,20,1 20,21,3 21,21,2 39,20,0 38,20,1 39,21,3 38,21,2
  knowledge_of_the_ages: 45,20,0 46,20,1 47,20,2 45,21,1 46,21,5 47,21,3 45,22,2 46,22,3 47,22,4 54,20,0 53,20,1 52,20,2 54,21,1 53,21,5 52,21,3 54,22,2 53,22,3 52,22,4
  melee_protection: 26,26,0 27,26,1 26,27,1 27,27,2 21,26,0 20,26,1 21,27,1 20,27,2 33,26,0 32,26,1 33,27,1 32,27,2 38,26,0 39,26,1 38,27,1 39,27,2
  fire_protection: 26,28,0 26,29,1 26,30,2 21,28,0 21,29,1 21,30,2 33,28,0 33,29,1 33,30,2 38,28,0 38,29,1 38,30,2
  blast_protection: 24,28,1 25,28,0 24,29,2 23,28,1 22,28,0 23,29,2 35,28,1 34,28,0 35,29,2 36,28,1 37,28,0 36,29,2
  projectile_protection: 27,24,0 27,25,1 20,24,0 20,25,1 32,24,0 32,25,1 39,24,0 39,25,1
  magic_protection: 27,28,0 27,29,1 20,28,0 20,29,1 32,28,0 32,29,1 39,28,0 39,29,1
  plated: 42,21,0 42,22,1 43,22,2 43,23,0
  toughened: 44,20,0 44,21,1 44,22,1 44,23,2 55,20,0 55,21,1 55,22,1 55,23,2
  vital: 22,23,0 25,23,1 22,24,1 23,24,1 24,24,1 25,24,1 23,25,1 24,25,2
  gilded: 24,26,0 24,27,1 25,27,2 23,26,0 23,27,1 22,27,2 35,26,0 35,27,1 34,27,2 36,26,0 36,27,1 37,27,2
  knockback_resistance: 22,22,0 23,22,1 24,22,1 25,22,0 23,23,1 24,23,2 37,22,0 36,22,1 35,22,1 34,22,0 36,23,1 35,23,2
  rayward: 22,31,0 23,31,1 24,31,2 25,31,0 37,31,0 36,31,1 35,31,2 34,31,0
  thorns: 25,29,2 24,30,0 25,30,1 22,29,2 23,30,0 22,30,1 34,29,2 35,30,0 34,30,1 37,29,2 36,30,0 37,30,1
  diamond: 46,23,0 47,23,1 46,24,1 47,24,2 53,23,0 52,23,1 53,24,1 52,24,2
  emerald: 42,24,0 43,24,1 42,25,1 43,25,1 42,26,1 43,26,2
  reinforced: 44,25,1 45,25,0 45,26,1 55,25,1 54,25,0 54,26,1
  mending_moss: 26,20,1 27,20,2 26,21,0 27,21,1 33,20,1 32,20,2 33,21,0 32,21,1
  soulbound: 25,25,0 26,25,1 25,26,2 22,25,0 21,25,1 22,26,2 34,25,0 33,25,1 34,26,2 37,25,0 38,25,1 37,26,2
  buoyant: 40,23,0 40,24,1 40,25,2 40,26,1
  elytra_flight: 32,22,0 33,22,1 33,23,1 33,24,2 34,23,2 34,24,3 39,22,0 38,22,1 38,23,1 38,24,2 37,23,2 37,24,3 20,22,1 27,22,1 20,23,2 27,23,2
  creative_flight: 42,20,0 43,20,1 43,21,2
  deft: 45,18,0 46,18,0 45,19,1 46,19,1 45,23,1 44,24,1 45,24,2
  hushed: 21,22,0 21,23,1 21,24,2 26,22,0 26,23,1 26,24,2 34,21,1 35,21,0 36,21,0 37,21,1
  double_jump: 45,17,0 46,17,0 44,18,1 47,18,1 44,19,2 47,19,2 40,22,1 41,22,0 42,23,2 54,23,0 54,24,1 55,24,1 32,23,1 39,23,1 44,26,1 44,27,2 45,27,1 46,27,1 47,27,2
  slow_glide: 44,16,1 45,16,0 46,16,0 47,16,1 44,17,2 47,17,2 22,21,1 25,21,1 35,24,0 36,24,0 35,25,1 36,25,1 23,21,0 24,21,0 21,31,0 26,31,0
leggings
  extra_slot: 6,24,0 7,24,1 6,25,2 7,25,3
  surgebound: 12,22,2 12,23,1 12,24,0 12,25,1
  netherite: 4,22,0 4,23,1
  socketed: 15,24,0 15,25,1
  knowledge_of_the_ages: 2,24,1 3,24,5 2,25,3 3,25,4
  melee_protection: 1,21,0 2,21,1 2,22,2
  fire_protection: 15,21,0 15,22,1 15,23,2
  blast_protection: 6,22,1 7,22,0 6,23,2 7,23,1
  projectile_protection: 5,21,0 5,22,1
  magic_protection: 3,21,0 3,22,1
  plated: 4,24,0 4,25,1
  toughened: 14,22,0 14,23,1 14,24,1 14,25,2
  vital: 5,20,0 6,20,1 6,21,2
  gilded: 14,20,1 15,20,0 14,21,2
  knockback_resistance: 0,25,0 1,25,1
  rayward: 2,20,0 3,20,1
  thorns: 7,20,2 7,21,1
  diamond: 4,20,0 4,21,2
  emerald: 0,22,0 1,22,1 0,23,1 1,23,1 0,24,1 1,24,2
  reinforced: 12,21,1 13,21,0 13,22,1
  mending_moss: 12,20,0 13,20,1
  soulbound: 0,20,0 1,20,1 0,21,2
  swift: 5,23,0 5,24,1 5,25,2
  springy: 13,23,0 13,24,1 13,25,2
boots
  extra_slot: 0,30,0 1,30,1 0,31,2 1,31,3
  surgebound: 3,26,2 3,27,1 3,28,0 3,29,1
  netherite: 12,26,0 13,26,1
  socketed: 4,26,0 4,27,1
  knowledge_of_the_ages: 14,30,1 15,30,5 14,31,3 15,31,4
  melee_protection: 14,26,0 15,26,1 14,27,1 15,27,2
  fire_protection: 0,29,0 1,29,1
  blast_protection: 7,30,0 7,31,1
  projectile_protection: 5,26,0 5,27,1
  magic_protection: 6,26,0 7,26,1 7,27,2
  plated: 5,30,0 5,31,1
  toughened: 6,29,0 6,30,1 6,31,2
  vital: 0,26,0 1,26,1 0,27,1 1,27,2
  gilded: 4,29,0 5,29,1
  knockback_resistance: 12,29,0 13,29,1
  rayward: 2,29,0 2,30,1
  thorns: 6,27,2 5,28,0 6,28,1
  diamond: 7,28,0 7,29,2
  emerald: 15,28,0 15,29,1
  reinforced: 2,26,0 2,27,1 2,28,0
  mending_moss: 12,30,1 13,30,2 12,31,0 13,31,1
  soulbound: 4,30,0 4,31,1
  high_step: 12,27,0 13,27,1 12,28,1 13,28,2
  soft_landing: 0,28,0 1,28,1
  tidewalker: 3,30,0 2,31,1 3,31,2
  water_walking: 8,16,1 9,16,0 10,16,0 11,16,1 8,17,0 9,17,0 10,17,1 11,17,0 8,18,0 9,18,1 10,18,0 11,18,1 8,19,2 9,19,1 10,19,1 11,19,2 4,28,1 14,28,1 14,29,2 4,25,1 5,25,0 6,25,0 7,25,1
heavy_helmet
  extra_slot: 33,2,0 34,2,1 33,3,2 34,3,3 28,9,0 27,9,1 28,10,2 27,10,3
  surgebound: 4,12,2 4,13,1 4,14,0 4,15,1 19,12,2 19,13,1 19,14,0 19,15,1
  netherite: 36,10,0 37,10,1 36,11,1 37,11,2 45,10,0 44,10,1 45,11,1 44,11,2
  socketed: 0,14,0 1,14,1 0,15,3 1,15,2 23,14,0 22,14,1 23,15,3 22,15,2
  knowledge_of_the_ages: 2,8,0 3,8,1 4,8,2 2,9,1 3,9,5 4,9,3 2,10,2 3,10,3 4,10,4 21,8,0 20,8,1 19,8,2 21,9,1 20,9,5 19,9,3 21,10,2 20,10,3 19,10,4
  melee_protection: 0,8,0 1,8,1 0,9,1 1,9,2 23,8,0 22,8,1 23,9,1 22,9,2
  fire_protection: 32,10,0 34,10,0 32,11,1 33,11,2 34,11,1 49,10,0 47,10,0 49,11,1 48,11,2 47,11,1
  blast_protection: 38,10,1 39,10,0 38,11,2 39,11,1 43,10,1 42,10,0 43,11,2 42,11,1
  projectile_protection: 5,12,0 5,13,1 5,14,0 18,12,0 18,13,1 18,14,0
  magic_protection: 6,8,0 7,8,1 7,9,2 17,8,0 16,8,1 16,9,2
  plated: 6,10,0 6,11,1 7,11,2 7,12,0 17,10,0 17,11,1 16,11,2 16,12,0
  toughened: 3,11,0 3,12,1 3,13,2 20,11,0 20,12,1 20,13,2
  vital: 0,12,0 1,12,1 0,13,1 1,13,2 23,12,0 22,12,1 23,13,1 22,13,2
  gilded: 37,2,1 37,3,2 30,2,1 30,3,2 24,9,1 24,10,2 31,9,1 31,10,2
  knockback_resistance: 5,9,0 6,9,1 5,10,2 18,9,0 17,9,1 18,10,2
  rayward: 35,2,0 36,2,1 32,2,0 31,2,1 26,9,0 25,9,1 29,9,0 30,9,1
  thorns: 42,14,2 41,15,0 42,15,1 37,14,2 38,15,0 37,15,1 25,11,2 26,12,0 25,12,1 30,11,2 29,12,0 30,12,1
  diamond: 38,14,0 39,14,1 40,14,1 41,14,2 39,15,1 40,15,2 29,11,0 28,11,1 27,11,1 26,11,2 28,12,1 27,12,2
  emerald: 6,13,0 7,13,1 6,14,1 7,14,1 6,15,1 7,15,2 17,13,0 16,13,1 17,14,1 16,14,1 17,15,1 16,15,2
  reinforced: 2,11,0 2,12,1 2,13,0 21,11,0 21,12,1 21,13,0
  mending_moss: 2,14,1 3,14,2 2,15,0 3,15,1 21,14,1 20,14,2 21,15,0 20,15,1
  soulbound: 0,10,0 1,10,1 0,11,2 1,11,0 23,10,0 22,10,1 23,11,2 22,11,0
  deep_breath: 37,16,3 38,16,1 39,16,0 40,16,0 41,16,1 42,16,3 38,17,2 39,17,2 40,17,2 41,17,2
  guarded_gaze: 31,3,1 32,3,0 35,3,0 36,3,1
  night_vision: 8,12,0 8,11,1 15,12,0 15,11,1 26,13,2 27,13,0 28,13,0 29,13,2 26,14,0 27,14,1 28,14,2 29,14,2 26,15,2 27,15,0 28,15,0 29,15,2
  goggles: 9,12,0 10,12,1 13,12,0 14,12,1 9,11,3 10,11,2 13,11,3 14,11,2
heavy_chestplate
  extra_slot: 48,8,0 49,8,1 48,9,2 49,9,3 63,8,0 62,8,1 63,9,2 62,9,3
  surgebound: 37,4,2 37,5,1 37,6,0 30,4,2 30,5,1 30,6,0 32,24,2 32,25,1 32,26,0 39,24,2 39,25,1 39,26,0
  netherite: 22,28,0 23,28,1 24,28,1 25,28,0 22,29,1 23,29,2 24,29,2 25,29,1 37,28,0 36,28,1 35,28,1 34,28,0 37,29,1 36,29,2 35,29,2 34,29,1
  socketed: 43,7,0 44,7,1 45,7,1 43,8,1 44,8,3 45,8,2 43,9,1 44,9,2 45,9,2
  knowledge_of_the_ages: 45,27,0 46,27,1 47,27,2 45,28,1 46,28,5 47,28,3 45,29,2 46,29,3 47,29,4 54,27,0 53,27,1 52,27,2 54,28,1 53,28,5 52,28,3 54,29,2 53,29,3 52,29,4
  melee_protection: 42,6,0 43,6,1 44,6,1 45,6,2 42,7,2
  fire_protection: 45,30,0 47,30,0 45,31,1 46,31,2 47,31,1 54,30,0 52,30,0 54,31,1 53,31,2 52,31,1
  blast_protection: 26,28,1 27,28,0 26,29,2 27,29,1 21,28,1 20,28,0 21,29,2 20,29,1 33,28,1 32,28,0 33,29,2 32,29,1 38,28,1 39,28,0 38,29,2 39,29,1
  projectile_protection: 41,30,0 42,30,1 41,31,1 42,31,0
  magic_protection: 42,27,0 43,27,1 43,28,2
  plated: 41,27,0 41,28,1 42,28,2 42,29,0
  toughened: 50,6,0 50,7,1 50,8,1 50,9,2 61,6,0 61,7,1 61,8,1 61,9,2
  vital: 32,3,0 35,3,1 32,4,1 33,4,1 34,4,1 35,4,1 33,5,1 34,5,2
  gilded: 40,29,1 41,29,0 40,30,2
  knockback_resistance: 25,30,0 26,30,1 25,31,2 22,30,0 21,30,1 22,31,2 34,30,0 33,30,1 34,31,2 37,30,0 38,30,1 37,31,2
  rayward: 31,6,0 32,6,1 33,6,1 34,6,1 35,6,2 36,6,0 38,26,0 37,26,1 36,26,1 35,26,1 34,26,2 33,26,0
  thorns: 27,30,2 26,31,0 27,31,1 20,30,2 21,31,0 20,31,1 32,30,2 33,31,0 32,31,1 39,30,2 38,31,0 39,31,1
  diamond: 23,30,0 24,30,1 23,31,1 24,31,2 36,30,0 35,30,1 36,31,1 35,31,2
  emerald: 51,6,0 52,6,1 51,7,1 52,7,1 51,8,1 52,8,2 60,6,0 59,6,1 60,7,1 59,7,1 60,8,1 59,8,2
  reinforced: 36,3,0 36,4,1 36,5,0 31,3,0 31,4,1 31,5,0 33,23,0 33,24,1 33,25,0 38,23,0 38,24,1 38,25,0
  mending_moss: 46,7,1 46,8,0 47,8,2 46,9,2 47,9,1
  soulbound: 47,6,0 48,6,1 47,7,2 48,7,0 63,6,1 63,7,0
  buoyant: 44,27,0 44,28,1 44,29,2 44,30,1 55,27,0 55,28,1 55,29,2 55,30,1
  elytra_flight: 32,20,0 33,20,1 33,21,1 34,21,2 33,22,2 39,20,0 38,20,1 38,21,1 37,21,2 38,22,2 30,2,0 37,2,0 30,3,1 37,3,1 31,2,2 36,2,2
  creative_flight: 32,2,0 33,2,1 34,2,1 35,2,0 33,3,2 34,3,2 37,22,0 36,22,1 35,22,1 34,22,0 36,23,2 35,23,2
  deft: 50,3,0 49,4,0 50,4,0 51,4,1 49,5,1 50,5,1 51,5,2 49,6,1 49,7,2
  hushed: 32,5,0 35,5,0 21,20,0 21,21,1 26,20,0 26,21,1 51,9,1 52,9,2 34,24,1 35,24,0 36,24,0 37,24,1 35,25,2 36,25,2
  double_jump: 50,2,0 49,3,1 51,3,1 48,4,2 52,4,2 62,6,0 62,7,1 46,6,0 42,8,0 42,9,1 32,22,0 39,22,0 32,23,1 39,23,1 45,25,1 46,25,1 44,26,2 47,26,2
  slow_glide: 48,0,1 49,0,0 50,0,0 51,0,0 52,0,1 48,1,2 49,1,1 50,1,1 51,1,1 52,1,2 59,9,0 60,9,1 35,20,0 36,20,0 35,21,1 36,21,1 22,21,1 23,21,0 24,21,0 25,21,1 30,2,0 31,2,0 36,2,0 37,2,0 30,3,1 37,3,1
heavy_leggings
  extra_slot: 37,3,0 37,4,1
  surgebound: 37,2,0 36,3,1 36,4,2
  netherite: 13,20,0 13,21,1
  socketed: 45,6,0 45,7,1
  knowledge_of_the_ages: 6,21,1 7,21,5 6,22,3 7,22,4
  melee_protection: 14,20,0 15,20,1 14,21,1 15,21,2
  fire_protection: 46,7,0 46,8,1
  blast_protection: 45,4,1 45,5,2
  projectile_protection: 5,20,0 5,21,1 5,22,0
  magic_protection: 47,6,0 47,7,1
  plated: 14,23,0 15,23,1
  toughened: 46,4,0 46,5,1 46,6,2
  vital: 47,4,0 47,5,1
  gilded: 14,22,0 15,22,1
  knockback_resistance: 44,6,0 44,7,2
  rayward: 35,2,0 36,2,1
  thorns: 35,3,2 35,4,1
  diamond: 6,20,0 7,20,1
  emerald: 44,8,0 45,8,1
  reinforced: 4,20,0 4,21,1 4,22,0
  mending_moss: 12,20,0 12,21,1
  soulbound: 44,4,0 44,5,1
  swift: 34,2,0 34,3,1 34,4,2
  springy: 12,22,0 12,23,1
heavy_boots
  extra_slot: 55,14,0 55,15,1
  surgebound: 54,4,0 54,5,1
  netherite: 54,3,0 55,3,1
  socketed: 62,14,0 62,15,1
  knowledge_of_the_ages: 12,27,0 13,27,1 14,27,2 12,28,1 13,28,5 14,28,3 12,29,2 13,29,3 14,29,4
  melee_protection: 54,1,0 55,1,1 54,2,1 55,2,2
  fire_protection: 60,14,0 60,15,1
  blast_protection: 50,14,1 50,15,2
  projectile_protection: 48,14,0 48,15,1
  magic_protection: 56,2,0 56,3,1
  plated: 57,2,0 57,3,1
  toughened: 53,14,0 53,15,1
  vital: 63,14,0 63,15,1
  gilded: 49,14,0 49,15,1
  knockback_resistance: 51,14,0 51,15,2
  rayward: 15,28,0 15,29,1
  thorns: 56,1,0 57,1,1
  diamond: 61,14,0 61,15,2
  emerald: 0,27,0 1,27,1 0,28,1 1,28,2
  reinforced: 55,4,0 55,5,1
  mending_moss: 56,4,1 57,4,2 56,5,0 57,5,1
  soulbound: 54,14,0 54,15,1
  high_step: 0,29,0 1,29,1 2,29,2
  soft_landing: 2,27,1 3,27,0 2,28,0 3,28,2
  tidewalker: 52,14,0 52,15,1
  water_walking: 0,31,1 1,31,0 2,31,0 3,31,1 4,31,1 5,31,0 6,31,0 7,31,1 12,31,1 13,31,0 14,31,0 15,31,1 5,30,1 6,30,2 1,30,2 14,30,2 4,24,1 5,24,0 6,24,0 7,24,1
"""


def colors(palette: str) -> list[tuple[int, int, int]]:
    return [tuple(bytes.fromhex(color)) for color in palette.split()]


def levels(modifier: str) -> list[list[tuple[int, int, int]]]:
    """The palettes of a modifier, one per level it has a sprite for."""
    if modifier != "knowledge_of_the_ages":
        return [colors(PALETTES[modifier])]
    first, last = colors(KNOWLEDGE_1), colors(KNOWLEDGE_3)
    middle = [tuple((a + b) // 2 for a, b in zip(low, high)) for low, high in zip(first, last)]
    return [first, middle, last]


def table(text: str):
    """Yields (item, modifier, pixel tokens) for each row."""
    item = None
    for line in text.strip().splitlines():
        if line.startswith("  "):
            modifier, pixels = line.strip().split(": ")
            yield item, modifier, pixels.split()
        else:
            item = line


def draw(directory: Path, size: tuple[int, int], item: str, modifier: str, pixels: list[tuple[int, int, int]]) -> None:
    for level, palette in enumerate(levels(modifier), start=1):
        image = Image.new("RGBA", size)
        for x, y, color in pixels:
            image.putpixel((x, y), palette[color] + (255,))
        suffix = "" if level == 1 else f"_{level}"
        image.save(directory / f"{item}_{modifier}{suffix}.png")


def main() -> None:
    ICONS.mkdir(parents=True, exist_ok=True)
    (WORN_SHEETS / "mods").mkdir(parents=True, exist_ok=True)
    for item, modifier, tokens in [*table(TOOLS), *table(ARMOR)]:
        draw(ICONS, (16, 16), item, modifier, [(int(t[0], 16), int(t[1], 16), int(t[2])) for t in tokens])
    for item, modifier, tokens in table(WORN):
        draw(WORN_SHEETS / "mods", (64, 32), item, modifier, [tuple(map(int, t.split(","))) for t in tokens])
    for layer in (1, 2):
        Image.new("RGBA", (64, 32)).save(WORN_SHEETS / f"modifier_marks_layer_{layer}.png")


if __name__ == "__main__":
    main()
