package com.goenc.healthsheetsync.health

import java.time.LocalDate
import java.time.Period

internal fun LocalDate.ageOn(date: LocalDate): Int? =
    if (isAfter(date)) null else Period.between(this, date).years
