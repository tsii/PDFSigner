# PDF Signer — ProGuard/R8 rules (T1 scaffold).
# Minification is disabled at scaffold stage; this file is the hook for later
# keep rules (e.g. PDF library reflection) once shrinking is enabled.

# Keep Kotlin metadata for libraries that reflect on it (added when needed).
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
