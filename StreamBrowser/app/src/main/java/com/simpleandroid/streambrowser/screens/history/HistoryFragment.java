package com.simpleandroid.streambrowser.screens.history;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.View;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.screens.browser.BrowserRequest;
import com.simpleandroid.streambrowser.screens.browser.BrowserViewModel;
import com.simpleandroid.streambrowser.screens.main.MainViewModel;
import com.simpleandroid.streambrowser.screens.sheet.SheetFragment;
import com.simpleandroid.streambrowser.screens.sheet.SheetRequest;
import com.simpleandroid.streambrowser.screens.stream.Stream;
import com.simpleandroid.streambrowser.screens.stream.StreamInfoFragment;
import com.simpleandroid.streambrowser.screens.stream.StreamViewModel;
import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.Dialogs;
import com.simpleandroid.streambrowser.utils.RecyclerAdapter;

public class HistoryFragment extends SheetFragment {

    private static final int MENU_OPEN_SOURCE = 1;
    private static final int MENU_REMOVE = 2;

    public HistoryFragment() {
        super(R.layout.fragment_history, R.string.navigation_title_history);
    }

    private BrowserViewModel browserViewModel;

    private HistoryViewModel historyViewModel;

    private MainViewModel mainViewModel;

    private StreamViewModel streamViewModel;

    private HistoryAdapter historyAdapter;

    private RecyclerView listView;

    private TextView emptyText;

    private TextInputEditText searchInput;

    private FloatingActionButton clearButton;

    private List<Stream> allStreams = new ArrayList<>();

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        browserViewModel = new ViewModelProvider(requireActivity()).get(BrowserViewModel.class);
        historyViewModel = new ViewModelProvider(requireActivity()).get(HistoryViewModel.class);
        mainViewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        streamViewModel = new ViewModelProvider(requireActivity()).get(StreamViewModel.class);

        listView = view.findViewById(R.id.fragment_history_list);
        emptyText = view.findViewById(R.id.fragment_history_text_empty);
        searchInput = view.findViewById(R.id.fragment_history_input_search);
        clearButton = view.findViewById(R.id.fragment_history_button_clear);

        historyAdapter = new HistoryAdapter();
        listView.setLayoutManager(new LinearLayoutManager(requireContext()));
        listView.setAdapter(historyAdapter);

        historyAdapter.setListener(new RecyclerAdapter.Listener<>() {
            @Override
            public void onClick(Stream stream) {
                AppUtils.closeKeyboard(searchInput);
                openInfoFragment(stream);
            }

            @Override
            public void onLongClick(Stream stream) {
                openStreamSourceUrl(stream);
            }
        });
        historyAdapter.setMoreListener(this::showMenu);

        historyViewModel.getHistoryList().observe(getViewLifecycleOwner(), streams -> {
            allStreams = streams != null ? streams : new ArrayList<>();
            applyFilter();
        });

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                applyFilter();
                listView.scrollToPosition(0);
            }
        });

        clearButton.setOnClickListener(v -> askToClearHistory());
    }

    //search

    private String getQuery() {
        return searchInput.getText() != null ? searchInput.getText().toString().trim() : "";
    }

    /** Every word of the query has to appear in the title, the page address or the stream address. */
    static boolean matches(Stream stream, String query) {
        if (query.isEmpty()) return true;
        String haystack = (stream.getDisplayTitle() + " " + stream.getSourceUrl() + " " + stream.getStreamUrl())
                .toLowerCase(Locale.ROOT);
        for (String word : query.toLowerCase(Locale.ROOT).split("\\s+")) {
            if (!haystack.contains(word)) return false;
        }
        return true;
    }

    private void applyFilter() {
        String query = getQuery();
        List<Stream> shown = new ArrayList<>();
        for (Stream stream : allStreams) {
            if (matches(stream, query)) shown.add(stream);
        }
        historyAdapter.set(shown);

        emptyText.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        emptyText.setText(allStreams.isEmpty()
                ? getString(R.string.history_empty)
                : getString(R.string.history_no_results, query));

        clearButton.setVisibility(allStreams.isEmpty() ? View.GONE : View.VISIBLE);
    }

    //actions

    private void showMenu(View anchor, Stream stream) {
        PopupMenu popup = new PopupMenu(anchor.getContext(), anchor);
        if (!stream.isLocalFile() && !stream.getSourceUrl().isEmpty()) {
            popup.getMenu().add(Menu.NONE, MENU_OPEN_SOURCE, 0, R.string.history_menu_open_source);
        }
        popup.getMenu().add(Menu.NONE, MENU_REMOVE, 1, R.string.history_menu_remove);
        popup.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == MENU_OPEN_SOURCE) {
                openStreamSourceUrl(stream);
            } else if (item.getItemId() == MENU_REMOVE) {
                historyViewModel.remove(stream);
            }
            return true;
        });
        popup.show();
    }

    private void openInfoFragment(Stream stream) {
        streamViewModel.setInfoStream(stream);
        mainViewModel.openSheet(new SheetRequest(StreamInfoFragment.class));
    }

    private void openStreamSourceUrl(Stream stream) {
        if (stream.isLocalFile() || stream.getSourceUrl().isEmpty()) return;
        browserViewModel.setRequestLoadUrl(new BrowserRequest(stream.getSourceUrl()));
        mainViewModel.closeSheet();
    }

    /** Never clears without asking: the history also holds the saved playback positions. */
    private void askToClearHistory() {
        Dialogs.confirm(
                requireContext(),
                R.string.dialog_history_clear_title,
                getString(R.string.dialog_history_clear_message),
                R.string.dialog_history_clear_positive,
                () -> historyViewModel.clearHistory()
        );
    }

}
