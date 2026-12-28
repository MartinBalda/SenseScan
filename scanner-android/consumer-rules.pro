# ML Kit creates its registrars by name. Its own rule keeps the classes, but since AGP 9 R8 no longer
# keeps a class's constructor with it, and without it no code is read.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
