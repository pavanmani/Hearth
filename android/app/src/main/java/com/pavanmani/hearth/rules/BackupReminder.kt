package com.pavanmani.hearth.rules

import java.time.LocalDate

/** True a week after starting without any backup, and then whenever the last one is over 30 days old. */
fun isBackupDue(lastExport: LocalDate?, startedOn: LocalDate, today: LocalDate): Boolean =
    if (lastExport == null) today >= startedOn.plusDays(7) else today > lastExport.plusDays(30)
