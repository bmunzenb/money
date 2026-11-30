package com.munzenberger.money.presentation.state

/** Where a form is in saving what's been entered in it. */
enum class SaveState {
    Idle,

    /** The form's values are being written to the repository; the form can't be edited until it's done. */
    Saving,

    /** The form's values were valid, but couldn't be written. The form can be edited and saved again. */
    Failed,
}
