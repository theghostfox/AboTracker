# WorkManager speichert den Klassennamen dauerhaft in seiner Datenbank. Er muss über App-Updates
# hinweg stabil bleiben, sonst laufen bereits geplante Erinnerungen ins Leere.
-keep class de.local.abotracker.worker.ReminderWorker { <init>(...); }

# Lesbare Stacktraces in Absturzberichten
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
