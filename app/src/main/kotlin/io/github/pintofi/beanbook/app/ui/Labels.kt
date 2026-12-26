package io.github.pintofi.beanbook.app.ui

import androidx.annotation.StringRes
import io.github.pintofi.beanbook.app.R
import io.github.pintofi.beanbook.core.domain.SpendingPeriod
import io.github.pintofi.beanbook.core.domain.Valuation

// The names of the choices defined outside the app module, which has the resources.

internal val Valuation.labelRes: Int
    @StringRes get() = when (this) {
        Valuation.UNITS -> R.string.valuation_units
        Valuation.COST -> R.string.valuation_cost
        Valuation.VALUE -> R.string.valuation_value
    }

internal val SpendingPeriod.labelRes: Int
    @StringRes get() = when (this) {
        SpendingPeriod.THIS_MONTH -> R.string.period_this_month
        SpendingPeriod.LAST_30_DAYS -> R.string.period_last_30_days
        SpendingPeriod.THIS_YEAR -> R.string.period_this_year
    }

internal val SpendingPeriod.shortLabelRes: Int
    @StringRes get() = when (this) {
        SpendingPeriod.THIS_MONTH -> R.string.period_month
        SpendingPeriod.LAST_30_DAYS -> R.string.period_30_days
        SpendingPeriod.THIS_YEAR -> R.string.period_year
    }
