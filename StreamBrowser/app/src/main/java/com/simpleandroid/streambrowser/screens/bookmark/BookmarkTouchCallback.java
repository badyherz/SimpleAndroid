package com.simpleandroid.streambrowser.screens.bookmark;

import android.graphics.Canvas;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;

/**
 * Long press a row and drag it:
 * - over other rows of its kind: reorders them
 * - onto a folder (or the "back" row of an open folder): moves the bookmark there
 */
public class BookmarkTouchCallback extends ItemTouchHelper.Callback {

    public interface Listener {
        /** A bookmark was dropped on a folder row or on the "back" row. */
        void onDropOnFolder(BookmarkRow bookmark, BookmarkRow target);

        /** The order of the rows changed. */
        void onReordered();
    }

    private final BookmarksAdapter adapter;

    private final Listener listener;

    private boolean dragging = false;

    private boolean moved = false;

    private RecyclerView.ViewHolder hovered;

    public BookmarkTouchCallback(BookmarksAdapter adapter, Listener listener) {
        this.adapter = adapter;
        this.listener = listener;
    }

    /** While true the list must not be replaced (the database change of an earlier drop may arrive late). */
    public boolean isDragging() {
        return dragging;
    }

    @Override
    public boolean isLongPressDragEnabled() {
        return true;
    }

    @Override
    public boolean isItemViewSwipeEnabled() {
        return false;
    }

    @Override
    public int getMovementFlags(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
        int position = viewHolder.getBindingAdapterPosition();
        if (position == RecyclerView.NO_POSITION) return 0;
        if (adapter.getRow(position).getType() == BookmarkRow.TYPE_UP) return 0;
        return makeMovementFlags(ItemTouchHelper.UP | ItemTouchHelper.DOWN, 0);
    }

    @Override
    public boolean onMove(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder, @NonNull RecyclerView.ViewHolder target) {
        int from = viewHolder.getBindingAdapterPosition();
        int to = target.getBindingAdapterPosition();
        if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false;

        //folders can only be moved among folders, bookmarks among bookmarks
        if (adapter.getRow(from).getType() != adapter.getRow(to).getType()) return false;

        adapter.moveRow(from, to);
        moved = true;
        return true;
    }

    @Override
    public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
    }

    @Override
    public void onSelectedChanged(RecyclerView.ViewHolder viewHolder, int actionState) {
        super.onSelectedChanged(viewHolder, actionState);
        if (actionState == ItemTouchHelper.ACTION_STATE_DRAG && viewHolder != null) {
            dragging = true;
            moved = false;
            viewHolder.itemView.setAlpha(0.92f);
        }
    }

    @Override
    public void onChildDraw(@NonNull Canvas canvas, @NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder,
                            float dX, float dY, int actionState, boolean isCurrentlyActive) {
        super.onChildDraw(canvas, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive);

        if (actionState != ItemTouchHelper.ACTION_STATE_DRAG || !isCurrentlyActive) return;

        int position = viewHolder.getBindingAdapterPosition();
        if (position == RecyclerView.NO_POSITION || adapter.getRow(position).getType() != BookmarkRow.TYPE_BOOKMARK) return;

        View item = viewHolder.itemView;
        float centerY = item.getTop() + item.getHeight() / 2f + dY;

        RecyclerView.ViewHolder found = null;
        for (int i = 0; i < recyclerView.getChildCount(); i++) {
            View child = recyclerView.getChildAt(i);
            if (child == item) continue;
            RecyclerView.ViewHolder holder = recyclerView.getChildViewHolder(child);
            int childPosition = holder.getBindingAdapterPosition();
            if (childPosition == RecyclerView.NO_POSITION) continue;
            int type = adapter.getRow(childPosition).getType();
            boolean target = type == BookmarkRow.TYPE_FOLDER || type == BookmarkRow.TYPE_UP;
            if (target && centerY >= child.getTop() && centerY <= child.getBottom()) {
                found = holder;
                break;
            }
        }
        setHovered(found);
    }

    private void setHovered(RecyclerView.ViewHolder holder) {
        if (holder == hovered) return;
        if (hovered != null) setHighlight(hovered, false);
        hovered = holder;
        if (hovered != null) setHighlight(hovered, true);
    }

    private void setHighlight(RecyclerView.ViewHolder holder, boolean highlighted) {
        if (holder.itemView instanceof MaterialCardView) {
            ((MaterialCardView) holder.itemView).setChecked(highlighted);
        }
    }

    @Override
    public void clearView(@NonNull RecyclerView recyclerView, @NonNull RecyclerView.ViewHolder viewHolder) {
        super.clearView(recyclerView, viewHolder);
        viewHolder.itemView.setAlpha(1f);

        RecyclerView.ViewHolder target = hovered;
        int draggedPosition = viewHolder.getBindingAdapterPosition();
        BookmarkRow dragged = draggedPosition != RecyclerView.NO_POSITION ? adapter.getRow(draggedPosition) : null;
        int targetPosition = target != null ? target.getBindingAdapterPosition() : RecyclerView.NO_POSITION;
        BookmarkRow targetRow = targetPosition != RecyclerView.NO_POSITION ? adapter.getRow(targetPosition) : null;

        setHovered(null);
        dragging = false;

        if (dragged != null && targetRow != null && dragged.getType() == BookmarkRow.TYPE_BOOKMARK) {
            moved = false;
            listener.onDropOnFolder(dragged, targetRow);
        } else if (moved) {
            moved = false;
            listener.onReordered();
        }
    }

}
