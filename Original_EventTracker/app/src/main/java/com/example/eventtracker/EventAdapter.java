package com.example.eventtracker;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;

public class EventAdapter extends RecyclerView.Adapter<EventAdapter.EventViewHolder> {

    public interface OnEventClickListener {
        void onEditClick(Event event);
        void onDeleteClick(Event event);
    }

    private final ArrayList<Event> eventList;
    private final OnEventClickListener listener;

    public EventAdapter(ArrayList<Event> eventList,
                        OnEventClickListener listener) {

        this.eventList = eventList;
        this.listener = listener;
    }

    public static class EventViewHolder extends RecyclerView.ViewHolder {

        TextView tvEventTitle;
        TextView tvEventDate;
        TextView tvEventTime;
        TextView tvEventLocation;

        Button btnEdit;
        Button btnDelete;

        public EventViewHolder(@NonNull View itemView) {
            super(itemView);

            tvEventTitle = itemView.findViewById(R.id.tvEventTitle);
            tvEventDate = itemView.findViewById(R.id.tvEventDate);
            tvEventTime = itemView.findViewById(R.id.tvEventTime);
            tvEventLocation = itemView.findViewById(R.id.tvEventLocation);

            btnEdit = itemView.findViewById(R.id.btnEdit);
            btnDelete = itemView.findViewById(R.id.btnDelete);
        }
    }

    @NonNull
    @Override
    public EventViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType) {

        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_event, parent, false);

        return new EventViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull EventViewHolder holder,
            int position) {

        Event event = eventList.get(position);

        holder.tvEventTitle.setText(event.getTitle());
        holder.tvEventDate.setText(event.getDate());
        holder.tvEventTime.setText(event.getTime());
        holder.tvEventLocation.setText(event.getLocation());

        holder.btnEdit.setOnClickListener(v ->
                listener.onEditClick(event));

        holder.btnDelete.setOnClickListener(v ->
                listener.onDeleteClick(event));
    }

    @Override
    public int getItemCount() {
        return eventList.size();
    }
}