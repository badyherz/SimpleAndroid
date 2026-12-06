package com.simpleandroid.streambrowser.screens.stream;

import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.utils.ImageUtils;
import com.simpleandroid.streambrowser.utils.RecyclerAdapter;
import com.simpleandroid.streambrowser.utils.UrlUtils;

public class StreamsAdapter extends RecyclerAdapter<Stream> {

    @Override
    public int getLayoutId() {
        return R.layout.card_stream;
    }

    @Override
    public RecyclerView.ViewHolder getViewHolder(View view) {
        return new Holder(view);
    }

    @Override
    public void onCreateView(RecyclerView.ViewHolder viewHolder, Stream stream) {
        Holder holder = (Holder) viewHolder;

        String file = UrlUtils.getFileNameFromUrl(stream.getStreamUrl());
        holder.fileText.setText(file.isEmpty() ? UrlUtils.getHostFromURL(stream.getStreamUrl()) : file);
        holder.fileText.setSelected(true);

        holder.urlText.setText(stream.getStreamUrl());

        if (!stream.getThumbnailUrls().isEmpty()) {
            ImageUtils.setImageViewFromUrl(holder.thumbnailImage, stream.getThumbnailUrls().get(0), R.drawable.icon_video, 4);
        } else {
            holder.thumbnailImage.setImageResource(R.drawable.icon_video);
        }
    }

    private static class Holder extends RecyclerView.ViewHolder {

        private final TextView fileText, urlText;

        private final ImageView thumbnailImage;

        public Holder(View view) {
            super(view);
            this.fileText = view.findViewById(R.id.card_stream_text_file);
            this.urlText = view.findViewById(R.id.card_stream_text_url);
            this.thumbnailImage = view.findViewById(R.id.card_stream_image_thumbnail);
        }
    }
}
