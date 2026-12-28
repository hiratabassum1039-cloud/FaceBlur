package com.example.faceblur.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.PopupMenu
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.faceblur.R
import com.example.faceblur.core.RecentEditsRepository
import com.example.faceblur.databinding.FragmentRecentsBinding
import com.example.faceblur.model.MediaType
import com.example.faceblur.model.RecentEditItem
import com.example.faceblur.ui.adapter.RecentEditsAdapter
import java.io.File

/**
 * RecentsFragment displays a list of recent edits with search, filter chips,
 * and options menu (Share, View, Delete with confirmation dialog).
 */
class RecentsFragment : Fragment() {

    private var _binding: FragmentRecentsBinding? = null
    private val binding get() = _binding!!

    private lateinit var repository: RecentEditsRepository
    private lateinit var adapter: RecentEditsAdapter

    private var currentSearchQuery: String = ""
    private enum class Filter { ALL, FACES, BACKGROUND }
    private var currentFilter = Filter.ALL

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentFilter = savedInstanceState?.getString("recentsFilter")
            ?.let { name -> Filter.values().firstOrNull { it.name == name } } ?: Filter.ALL
        currentSearchQuery = savedInstanceState?.getString("recentsQuery").orEmpty()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("recentsFilter", currentFilter.name)
        outState.putString("recentsQuery", currentSearchQuery)
        super.onSaveInstanceState(outState)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRecentsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        repository = RecentEditsRepository(requireContext())

        setupRecyclerView()
        setupSearchAndFilters()
        loadData()
    }

    override fun onResume() {
        super.onResume()
        loadData()
    }

    private fun setupRecyclerView() {
        adapter = RecentEditsAdapter(
            items = emptyList(),
            onItemClick = { item -> openItemView(item) },
            onOptionsClick = { item, anchorView -> showOptionsMenu(item, anchorView) }
        )
        binding.rvRecents.layoutManager = LinearLayoutManager(requireContext())
        binding.rvRecents.adapter = adapter
    }

    private fun setupSearchAndFilters() {
        binding.etSearch.setText(currentSearchQuery)
        binding.etSearch.setSelection(binding.etSearch.length())
        binding.btnClearSearch.setOnClickListener { binding.etSearch.text?.clear() }
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                currentSearchQuery = s?.toString() ?: ""
                binding.btnClearSearch.visibility = if (currentSearchQuery.isEmpty()) View.GONE else View.VISIBLE
                loadData()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.btnClearSearch.visibility = if (currentSearchQuery.isEmpty()) View.GONE else View.VISIBLE
        binding.chipAll.setOnClickListener { selectFilter(Filter.ALL) }
        binding.chipFaces.setOnClickListener { selectFilter(Filter.FACES) }
        binding.chipBackground.setOnClickListener { selectFilter(Filter.BACKGROUND) }
        binding.btnFilterMenu.setOnClickListener { anchor ->
            val menu = PopupMenu(requireContext(), anchor)
            menu.menu.add(0, 1, 0, R.string.recents_filter_all)
            menu.menu.add(0, 2, 1, R.string.recents_filter_faces)
            menu.menu.add(0, 3, 2, R.string.recents_filter_background)
            menu.setOnMenuItemClickListener {
                selectFilter(when (it.itemId) {
                    2 -> Filter.FACES
                    3 -> Filter.BACKGROUND
                    else -> Filter.ALL
                })
                true
            }
            menu.show()
        }
        updateFilterAppearance()
    }

    private fun selectFilter(filter: Filter) {
        currentFilter = filter
        updateFilterAppearance()
        loadData()
    }

    private fun updateFilterAppearance() {
        binding.chipAll.isSelected = currentFilter == Filter.ALL
        binding.chipFaces.isSelected = currentFilter == Filter.FACES
        binding.chipBackground.isSelected = currentFilter == Filter.BACKGROUND
    }

    private fun loadData() {
        val all = repository.getRecentEdits()
        val query = currentSearchQuery.trim()
        val filteredList = all.filter { item ->
            val matchesFilter = when (currentFilter) {
                Filter.ALL -> true
                Filter.FACES -> !RecentEditsAdapter.isBackgroundBlur(item)
                Filter.BACKGROUND -> RecentEditsAdapter.isBackgroundBlur(item)
            }
            matchesFilter && (query.isEmpty() || item.title.contains(query, ignoreCase = true))
        }
        adapter.updateItems(filteredList)

        if (filteredList.isEmpty()) {
            val noRecords = all.isEmpty() && query.isEmpty() && currentFilter == Filter.ALL
            binding.tvEmptyMessage.setText(if (noRecords) R.string.recents_empty_title else R.string.recents_no_match)
            binding.tvEmptyDescription.setText(if (noRecords) R.string.recents_empty_description else R.string.recents_no_match_description)
            binding.containerEmpty.visibility = View.VISIBLE
            binding.rvRecents.visibility = View.GONE
        } else {
            binding.containerEmpty.visibility = View.GONE
            binding.rvRecents.visibility = View.VISIBLE
        }
    }

    private fun openItemView(item: RecentEditItem) {
        val bundle = bundleOf(
            "resultUri" to item.filePath,
            "previewOnly" to true,
            "title" to item.title,
            "mediaType" to item.mediaType.name,
            "blurType" to item.blurType,
            "faceCount" to item.faceCount
        )
        findNavController().navigate(R.id.action_RecentsFragment_to_ExportResultFragment, bundle)
    }

    private fun showOptionsMenu(item: RecentEditItem, anchorView: View) {
        val popup = PopupMenu(requireContext(), anchorView)
        popup.menu.add(0, 1, 0, "Share")
        popup.menu.add(0, 2, 1, "View")
        popup.menu.add(0, 3, 2, "Delete")

        popup.setOnMenuItemClickListener { menuItem: MenuItem ->
            when (menuItem.itemId) {
                1 -> {
                    shareItem(item)
                    true
                }
                2 -> {
                    openItemView(item)
                    true
                }
                3 -> {
                    confirmDeleteDialog(item)
                    true
                }
                else -> false
            }
        }
        popup.show()
    }

    private fun shareItem(item: RecentEditItem) {
        val uri = Uri.parse(item.filePath)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = if (item.mediaType == MediaType.VIDEO) "video/*" else "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = android.content.ClipData.newRawUri("Media", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, "Share Recent Edit"))
    }

    private fun confirmDeleteDialog(item: RecentEditItem) {
        AlertDialog.Builder(requireContext())
            .setTitle("Delete Recent Edit")
            .setMessage("Remove '${item.title}' from Recents? The gallery file will be kept.")
            .setPositiveButton("Delete") { _, _ ->
                val success = repository.deleteRecentEdit(item.id)
                if (success) {
                    Toast.makeText(context, "Item deleted", Toast.LENGTH_SHORT).show()
                    loadData()
                } else {
                    Toast.makeText(context, "Failed to delete item", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
