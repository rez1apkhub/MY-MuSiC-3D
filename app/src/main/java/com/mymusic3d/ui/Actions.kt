package com.mymusic3d.ui

import com.mymusic3d.data.Song

class Actions(
    val pickLrc: () -> Unit,
    val delete: (Song) -> Unit,
    val backup: () -> Unit,
    val restore: () -> Unit,
    val pickHoloAuto: () -> Unit,
    val pickHoloRaw: () -> Unit
)
