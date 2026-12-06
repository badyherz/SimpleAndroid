package com.simpleandroid.streambrowser.screens.bookmark;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.utils.ImageUtils;

/** Shows folders and bookmarks. Rows can be reordered by dragging (see {@link BookmarkTouchCallback}). */
public class BookmarksAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    private List<BookmarkRow> rows = new ArrayList<>();

    public interface Listener {
        void onBookmarkClick(Bookmark bookmark);

        void onBookmarkMore(View anchor, Bookmark bookmark);

        void onFolderClick(BookmarkFolder folder);

        void onFolderMore(View anchor, BookmarkFolder folder);

        void onUpClick();
    }

    private Listener listener;

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    //rows

    public void setRows(List<BookmarkRow> newRows) {
        List<BookmarkRow> old = rows;
        List<BookmarkRow> updated = new ArrayList<>(newRows);

        DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return old.size();
            }

            @Override
            public int getNewListSize() {
                return updated.size();
            }

            @Override
            public boolean areItemsTheSame(int oldPosition, int newPosition) {
                return old.get(oldPosition).getKey().equals(updated.get(newPosition).getKey());
            }

            @Override
            public boolean areContentsTheSame(int oldPosition, int newPosition) {
                return old.get(oldPosition).sameContent(updated.get(newPosition));
            }
        });

        rows = updated;
        diff.dispatchUpdatesTo(this);
    }

    public List<BookmarkRow> getRows() {
        return rows;
    }

    public BookmarkRow getRow(int position) {
        return rows.get(position);
    }

    /** Moves a row while it is dragged. */
    public void moveRow(int from, int to) {
        Collections.swap(rows, from, to);
        notifyItemMoved(from, to);
    }

    @Override
    public int getItemCount() {
        return rows.size();
    }

    @Override
    public int getItemViewType(int position) {
        return rows.get(position).getType();
    }

    //views

    @NonNull
    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        LayoutInflater inflater = LayoutInflater.from(parent.getContext());
        if (viewType == BookmarkRow.TYPE_BOOKMARK) {
            return new BookmarkHolder(inflater.inflate(R.layout.card_bookmark, parent, false));
        }
        return new FolderHolder(inflater.inflate(R.layout.card_folder, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
        BookmarkRow row = rows.get(position);

        if (holder instanceof BookmarkHolder) {
            bindBookmark((BookmarkHolder) holder, row.getBookmark());
        } else {
            bindFolder((FolderHolder) holder, row);
        }
    }

    private void bindBookmark(BookmarkHolder holder, Bookmark bookmark) {
        Bitmap favicon = ImageUtils.bitmapFromBytes(bookmark.getFavicon());
        if (favicon != null) {
            holder.favicon.setImageBitmap(favicon);
        } else {
            holder.favicon.setImageResource(R.drawable.icon_bookmark);
        }

        String title = bookmark.getTitle();
        holder.title.setText(title != null && !title.trim().isEmpty() ? title : bookmark.getUrl());
        holder.title.setSelected(true);
        holder.url.setText(bookmark.getUrl());

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onBookmarkClick(bookmark);
        });
        holder.more.setOnClickListener(v -> {
            if (listener != null) listener.onBookmarkMore(v, bookmark);
        });
    }

    private void bindFolder(FolderHolder holder, BookmarkRow row) {
        BookmarkFolder folder = row.getFolder();
        Context context = holder.itemView.getContext();

        if (row.getType() == BookmarkRow.TYPE_UP) {
            holder.icon.setImageResource(R.drawable.icon_folder_open);
            holder.title.setText(folder.getName());
            holder.subtitle.setText(R.string.bookmarks_folder_back_hint);
            holder.more.setVisibility(View.GONE);
            holder.itemView.setOnClickListener(v -> {
                if (listener != null) listener.onUpClick();
            });
        } else {
            holder.icon.setImageResource(R.drawable.icon_folder);
            holder.title.setText(folder.getName());
            holder.subtitle.setText(context.getResources().getQuantityString(
                    R.plurals.bookmarks_folder_count, row.getBookmarkCount(), row.getBookmarkCount()));
            holder.more.setVisibility(View.VISIBLE);
            holder.itemView.setOnClickListener(v -> {
                if (listener != null) listener.onFolderClick(folder);
            });
            holder.more.setOnClickListener(v -> {
                if (listener != null) listener.onFolderMore(v, folder);
            });
        }
        ((com.google.android.material.card.MaterialCardView) holder.itemView).setChecked(false);
    }

    static class BookmarkHolder extends RecyclerView.ViewHolder {
        final ImageView favicon;
        final TextView title;
        final TextView url;
        final ImageButton more;

        BookmarkHolder(View view) {
            super(view);
            favicon = view.findViewById(R.id.card_bookmark_image_favicon);
            title = view.findViewById(R.id.card_bookmark_text_title);
            url = view.findViewById(R.id.card_bookmark_text_url);
            more = view.findViewById(R.id.card_bookmark_button_more);
        }
    }

    static class FolderHolder extends RecyclerView.ViewHolder {
        final ImageView icon;
        final TextView title;
        final TextView subtitle;
        final ImageButton more;

        FolderHolder(View view) {
            super(view);
            icon = view.findViewById(R.id.card_folder_image_icon);
            title = view.findViewById(R.id.card_folder_text_title);
            subtitle = view.findViewById(R.id.card_folder_text_subtitle);
            more = view.findViewById(R.id.card_folder_button_more);
        }
    }

}
