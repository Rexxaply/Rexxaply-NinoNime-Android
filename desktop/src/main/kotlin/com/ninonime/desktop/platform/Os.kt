package com.ninonime.desktop.platform

val isWindows: Boolean = System.getProperty("os.name").orEmpty().startsWith("Windows")
