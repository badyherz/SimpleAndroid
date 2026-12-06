package com.simpleandroid.streambrowser.screens.stream;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.screens.browser.BrowserViewModel;
import com.simpleandroid.streambrowser.screens.main.MainViewModel;
import com.simpleandroid.streambrowser.screens.sheet.SheetFragment;
import com.simpleandroid.streambrowser.screens.sheet.SheetRequest;
import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.RecyclerAdapter;

public class StreamsFragment extends SheetFragment {

    public StreamsFragment() {
        super(R.layout.fragment_streams, R.string.navigation_title_streams);
    }

    private MainViewModel mainViewModel;

    private StreamViewModel streamViewModel;

    /** Registered when the fragment is created (it has to be registered before the fragment is started). */
    private final ActivityResultLauncher<String[]> filePicker = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),
            this::playLocalFile
    );

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        StreamsAdapter streamsAdapter = new StreamsAdapter();

        RecyclerView listView = view.findViewById(R.id.fragment_streams_list);
        TextView emptyText = view.findViewById(R.id.fragment_streams_text_empty);

        BrowserViewModel browserViewModel = new ViewModelProvider(requireActivity()).get(BrowserViewModel.class);
        browserViewModel.getStreams().observe(getViewLifecycleOwner(), streams -> {
            List<Stream> newestFirst = new ArrayList<>(streams);
            Collections.reverse(newestFirst);
            streamsAdapter.set(newestFirst);
            emptyText.setVisibility(newestFirst.isEmpty() ? View.VISIBLE : View.GONE);
        });

        mainViewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        streamViewModel = new ViewModelProvider(requireActivity()).get(StreamViewModel.class);

        ExtendedFloatingActionButton streamFileButton = view.findViewById(R.id.fragment_streams_button_stream_file);
        streamFileButton.setOnClickListener(v -> filePicker.launch(new String[]{"video/*", "audio/*", "application/x-mpegURL", "application/vnd.apple.mpegurl"}));

        listView.setLayoutManager(new LinearLayoutManager(requireContext()));
        listView.setAdapter(streamsAdapter);

        streamsAdapter.setListener(new RecyclerAdapter.Listener<>() {
            @Override
            public void onClick(Stream stream) {
                openInfoFragment(stream);
            }

            @Override
            public void onLongClick(Stream stream) {
                AppUtils.openShareDialog(requireContext(), stream.getStreamUrl());
            }
        });
    }

    private void openInfoFragment(Stream stream) {
        streamViewModel.setInfoStream(stream);
        mainViewModel.openSheet(new SheetRequest(StreamInfoFragment.class));
    }

    private void playLocalFile(@Nullable Uri uri) {
        if (uri == null) return;

        try { //so the file can be opened again later (continue where you stopped)
            requireContext().getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException | IllegalArgumentException e) {
            AppUtils.log("takePersistableUriPermission()", e);
        }

        String fileName = AppUtils.getFileNameFromUri(getApplicationContext(), uri);
        Stream stream = new Stream(
                uri.toString(),
                "",
                fileName,
                new HashMap<>(),
                new ArrayList<>(),
                new ArrayList<>(),
                0L
        );
        stream.setUseProxy(true); //the Chromecast cannot read content:// addresses
        openInfoFragment(stream);
    }

}
