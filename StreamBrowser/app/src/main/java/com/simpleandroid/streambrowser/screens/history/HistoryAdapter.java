package com.simpleandroid.streambrowser.screens.history;

import android.content.Context;
import android.text.format.DateUtils;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.progressindicator.LinearProgressIndicator;

import java.util.function.BiConsumer;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.screens.stream.Stream;
import com.simpleandroid.streambrowser.utils.RecyclerAdapter;
import com.simpleandroid.streambrowser.utils.ResumeRules;
import com.simpleandroid.streambrowser.utils.UrlUtils;

public class HistoryAdapter extends RecyclerAdapter<Stream> {

    private BiConsumer<View, Stream> moreListener;

    /** Called with the button when the "more" button of a card is pressed. */
    public void setMoreListener(BiConsumer<View, Stream> moreListener) {
        this.moreListener = moreListener;
    }

    @Override
    public int getLayoutId() {
        return R.layout.card_history;
    }

    @Override
    public RecyclerView.ViewHolder getViewHolder(View view) {
        return new Holder(view);
    }

    @Override
    public void onCreateView(RecyclerView.ViewHolder viewHolder, Stream stream) {
        Holder holder = (Holder) viewHolder;
        Context context = holder.itemView.getContext();

        holder.titleText.setText(stream.getDisplayTitle());
        holder.titleText.setSelected(true);

        String source = UrlUtils.getHostFromURL(stream.getSourceUrl());
        if (stream.isLocalFile() || source.isEmpty()) {
            source = context.getString(R.string.card_history_local_file);
        }
        holder.sourceText.setText(context.getString(R.string.card_history_source, source));

        String file = UrlUtils.getFileNameFromUrl(stream.getStreamUrl());
        holder.fileText.setText(context.getString(R.string.card_history_file, file));

        //position
        long position = stream.getStartTime();
        long duration = stream.getDurationMs();
        if (position == -1) {
            holder.timeText.setText(R.string.card_history_live);
            holder.progress.setVisibility(View.GONE);
        } else if (position > 0 && duration > 0) {
            holder.timeText.setText(context.getString(R.string.card_history_time_of,
                    ResumeRules.formatTime(position), ResumeRules.formatTime(duration)));
            holder.progress.setMax(1000);
            holder.progress.setProgress((int) Math.min(1000, position * 1000 / duration));
            holder.progress.setVisibility(View.VISIBLE);
        } else if (position > 0) {
            holder.timeText.setText(ResumeRules.formatTime(position));
            holder.progress.setVisibility(View.GONE);
        } else {
            holder.timeText.setText("");
            holder.progress.setVisibility(View.GONE);
        }

        //when
        if (stream.getLastPlayed() > 0) {
            holder.playedText.setVisibility(View.VISIBLE);
            holder.playedText.setText(DateUtils.getRelativeTimeSpanString(
                    stream.getLastPlayed(), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS));
        } else {
            holder.playedText.setVisibility(View.GONE);
        }

        holder.moreButton.setOnClickListener(v -> {
            if (moreListener != null) moreListener.accept(v, stream);
        });
    }

    private static class Holder extends RecyclerView.ViewHolder {

        private final TextView titleText, sourceText, fileText, timeText, playedText;

        private final LinearProgressIndicator progress;

        private final ImageButton moreButton;

        public Holder(View view) {
            super(view);
            this.titleText = view.findViewById(R.id.card_history_text_title);
            this.sourceText = view.findViewById(R.id.card_history_text_source);
            this.fileText = view.findViewById(R.id.card_history_text_file);
            this.timeText = view.findViewById(R.id.card_history_text_time);
            this.playedText = view.findViewById(R.id.card_history_text_played);
            this.progress = view.findViewById(R.id.card_history_progress);
            this.moreButton = view.findViewById(R.id.card_history_button_more);
        }
    }
}
