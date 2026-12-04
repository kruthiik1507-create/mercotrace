package com.mercotrace.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mercotrace.app.MercotraceApp
import com.mercotrace.app.data.Session

@Composable
fun session(): Session = (LocalContext.current.applicationContext as MercotraceApp).session

/** Creates a ViewModel that receives the app [Session]. [key] separates instances (e.g. per profile id). */
@Composable
inline fun <reified VM : ViewModel> sessionViewModel(key: String? = null, crossinline create: (Session) -> VM): VM {
    val s = session()
    return viewModel(key = key, factory = viewModelFactory { initializer { create(s) } })
}
