# SPDX-License-Identifier: AGPL-3.0-or-later
# Copyright (C) 2026 Lucas04-nhr

# Keep file and line numbers so stack traces can be decoded with the uploaded mapping.txt.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# Xposed entry point, loaded by name from META-INF/xposed/java_init.list. Its callbacks override
# io.github.libxposed.api.XposedModule, which is only on the compile classpath (compileOnly).
-keep class top.lucas04.hyperpasskey.Hook { *; }
# Hook callbacks (lambdas passed to intercept) implement libxposed interfaces; their method names
# must match the API that the framework provides at runtime.
-keepclassmembers class * implements io.github.libxposed.api.** { <methods>; }
-dontwarn io.github.libxposed.api.**
-dontwarn io.github.libxposed.annotation.**
