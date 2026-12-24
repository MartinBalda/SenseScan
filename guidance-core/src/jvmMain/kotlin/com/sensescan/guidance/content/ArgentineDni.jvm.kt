package com.sensescan.guidance.content

import java.util.Calendar

internal actual fun currentCalendarYear(): Int = Calendar.getInstance().get(Calendar.YEAR)
