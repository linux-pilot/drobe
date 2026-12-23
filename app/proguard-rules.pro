# ML Kit creates these by reflection. The library's own rule keeps the classes but not their constructors, which R8 full mode then strips.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
