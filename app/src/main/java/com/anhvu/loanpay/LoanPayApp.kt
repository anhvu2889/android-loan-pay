package com.anhvu.loanpay

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

// ARCH: the Application class stays empty on purpose — all object graphs are
// declared in Hilt modules next to the code they wire. // VS-IOS: the iOS twin
// builds its composition root by hand in the App struct; Hilt generates the
// equivalent wiring from annotations at compile time, trading explicitness for
// compile-checked completeness.
@HiltAndroidApp
class LoanPayApp : Application()
