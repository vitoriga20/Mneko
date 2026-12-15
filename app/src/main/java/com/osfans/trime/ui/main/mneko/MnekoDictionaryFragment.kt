/*
 * SPDX-FileCopyrightText: 2025 Mneko contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.osfans.trime.ui.main.mneko

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.osfans.trime.R
import com.osfans.trime.data.userdict.UserDictManager
import com.osfans.trime.ui.main.MainViewModel
import com.osfans.trime.util.importErrorDialog
import com.osfans.trime.util.toast
import io.github.whiredplanck.storageaccess.StorageAccess
import io.github.whiredplanck.storageaccess.StorageDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MnekoDictionaryFragment : Fragment() {
    private val viewModel: MainViewModel by activityViewModels()
    private val storageAccess = StorageAccess(this)
    private lateinit var page: MnekoPage
    private var dictionaries: List<String> = emptyList()
    private var beingImported: String? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        page = MnekoPage(requireContext())
        build()
        loadDictionaries()
        return page.root
    }

    /** 词典列表来自 librime，须等引擎就绪后再取，避免在 UI 线程触碰原生层。 */
    private fun loadDictionaries() {
        viewLifecycleOwner.lifecycleScope.launch {
            dictionaries =
                runCatching {
                    viewModel.rime.runOnReady { UserDictManager.getUserDictList().toList() }
                }.getOrDefault(emptyList())
            build()
        }
    }

    private fun build() {
        page.reset()
        page.detailHeader(
            getString(R.string.mneko_ui_kicker_dictionary),
            getString(R.string.mneko_ui_entry_dict),
            getString(R.string.mneko_ui_desc_dictionary),
        ) { findNavController().navigateUp() }

        if (dictionaries.isEmpty()) {
            page.card { addView(page.text(getString(R.string.mneko_ui_dict_empty), R.dimen.mneko_text_body, R.color.mneko_muted)) }
        } else {
            page.card {
                dictionaries.forEachIndexed { index, name ->
                    if (index > 0) addView(page.hairline())
                    page.actionRow(
                        title = name,
                        desc = getString(R.string.mneko_ui_dict_actions),
                        target = this,
                    ) { showActions(name) }
                }
            }
        }
        page.secondaryButton(getString(R.string.mneko_ui_dict_import)) {
            lifecycleScope.launch {
                val picked = storageAccess.pickFile(mimeTypes = arrayOf("text/plain")) ?: return@launch
                importFromDoc(picked, merge = true)
            }
        }
    }

    private fun showActions(name: String) {
        val actions =
            arrayOf(
                getString(R.string.backup),
                getString(R.string.import_),
                getString(R.string.export),
            )
        AlertDialog
            .Builder(requireContext())
            .setTitle(name)
            .setItems(actions) { _, which ->
                when (which) {
                    0 -> backup(name)
                    1 -> {
                        beingImported = name
                        lifecycleScope.launch {
                            val picked = storageAccess.pickFile(mimeTypes = arrayOf("text/plain")) ?: return@launch
                            importFromDoc(picked)
                        }
                    }

                    2 -> export(name)
                }
            }.setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun backup(name: String) {
        lifecycleScope.launch {
            val success = withContext(Dispatchers.IO) { UserDictManager.backupUserDict(name) }
            if (success) {
                requireContext().toast(getString(R.string.backed_up_x_to_sync_dir, name))
            }
        }
    }

    private fun export(name: String) {
        lifecycleScope.launch {
            try {
                val doc =
                    storageAccess.createFile(filename = "$name.txt", mimeType = "text/plain") ?: return@launch
                val count =
                    withContext(Dispatchers.IO) {
                        StorageAccess.writeFile(doc.uri) { output ->
                            output.buffered().use { outs ->
                                UserDictManager.exportUserDict(outs, name, doc.name)
                            }
                        }
                    }.getOrThrow()
                requireContext().toast(getString(R.string.exported_n_entries, count))
            } catch (throwable: Throwable) {
                requireContext().toast(throwable)
            }
        }
    }

    private fun importFromDoc(doc: StorageDocument, merge: Boolean = false) {
        lifecycleScope.launch {
            try {
                if (merge) {
                    val result =
                        StorageAccess.readFile(doc.uri) { input ->
                            UserDictManager.restoreUserDict(input, doc.name)
                        }
                    if (result.isSuccess) {
                        requireContext().toast(getString(R.string.restored_from_x, doc.name))
                        loadDictionaries()
                    }
                } else {
                    val name = beingImported ?: return@launch
                    beingImported = null
                    val count =
                        StorageAccess.readFile(doc.uri) { input ->
                            UserDictManager.importUserDict(input, name, doc.name).getOrThrow()
                        }
                    requireContext().toast(getString(R.string.import_n_entries, count))
                    loadDictionaries()
                }
            } catch (throwable: Throwable) {
                requireContext().importErrorDialog(throwable)
            }
        }
    }
}
