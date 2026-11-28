# SMSentry release shrinker rules.
# Keep app classes intact until device/instrumentation coverage is complete; R8 can still shrink unused dependencies.
-keep class ir.smsentry.app.** { *; }
-keepattributes *Annotation*
