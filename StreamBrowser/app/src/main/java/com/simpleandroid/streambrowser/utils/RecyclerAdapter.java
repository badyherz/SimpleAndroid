package com.simpleandroid.streambrowser.utils;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public abstract class RecyclerAdapter<T> extends RecyclerView.Adapter<RecyclerView.ViewHolder> {

    public abstract int getLayoutId();

    public abstract RecyclerView.ViewHolder getViewHolder(View view);

    public abstract void onCreateView(RecyclerView.ViewHolder viewHolder, T element);

    @Override
    public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int viewType) {
        LayoutInflater layoutInflater = LayoutInflater.from(parent.getContext());
        View view = layoutInflater.inflate(getLayoutId(), parent, false);
        return getViewHolder(view);
    }

    @Override
    public void onBindViewHolder(RecyclerView.ViewHolder viewHolder, int position) {
        T element = list.get(position);

        View rootView = viewHolder.itemView;

        rootView.setOnClickListener(view -> {
            if (listener != null) listener.onClick(element);
        });

        rootView.setOnLongClickListener(view -> {
            if (listener == null) return false;
            listener.onLongClick(element);
            return true;
        });

        onCreateView(viewHolder, element);
    }

    @Override
    public int getItemCount() {
        return list.size();
    }

    //list

    private List<T> list = new ArrayList<>();

    public void set(List<T> newList) {
        this.list = newList != null ? new ArrayList<>(newList) : new ArrayList<>();
        notifyDataSetChanged();
    }

    public T get(int position) {
        return list.get(position);
    }

    //listener

    private Listener<T> listener;

    public void setListener(Listener<T> listener) {
        this.listener = listener;
    }

    public interface Listener<T> {
        void onClick(T element);

        void onLongClick(T element);
    }
}
