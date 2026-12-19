package com.example.eventtracker;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import java.util.Objects;

public class EventAdapter extends ListAdapter<Event, EventAdapter.EventViewHolder> {

    public interface OnEventClickListener {
        void onEditClick(Event event);
        void onDeleteClick(Event event);
    }

    private final OnEventClickListener listener;

    EventAdapter(OnEventClickListener listener) {
        super(new DiffUtil.ItemCallback<Event>() {
            @Override
            public boolean areItemsTheSame(@NonNull Event left, @NonNull Event right) {
                return left.id == right.id;
            }

            @Override
            public boolean areContentsTheSame(@NonNull Event left, @NonNull Event right) {
                EventDraft a = left.details;
                EventDraft b = right.details;
                return a.start == b.start && a.end == b.end && a.leadMinutes == b.leadMinutes
                        && a.title.equals(b.title) && a.zone.equals(b.zone)
                        && a.location.equals(b.location) && a.notes.equals(b.notes)
                        && Objects.equals(left.reminderStatus, right.reminderStatus);
            }
        });
        this.listener = listener;
    }

    public static class EventViewHolder extends RecyclerView.ViewHolder {

        TextView tvEventTitle;
        TextView tvEventDate;
        TextView tvEventTime;
        TextView tvEventLocation;
        TextView tvReminder;

        Button btnEdit;
        Button btnDelete;

        public EventViewHolder(@NonNull View itemView) {
            super(itemView);

            tvEventTitle = itemView.findViewById(R.id.tvEventTitle);
            tvEventDate = itemView.findViewById(R.id.tvEventDate);
            tvEventTime = itemView.findViewById(R.id.tvEventTime);
            tvEventLocation = itemView.findViewById(R.id.tvEventLocation);
            tvReminder = itemView.findViewById(R.id.tvReminder);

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

        Event event = getItem(position);
        EventDraft draft = event.details;
        holder.tvEventTitle.setText(draft.title);
        holder.tvEventDate.setText("Starts " + EventTimes.format(draft.start, draft.zone));
        holder.tvEventTime.setText("Ends " + EventTimes.format(draft.end, draft.zone));
        holder.tvEventLocation.setText(draft.location);
        holder.tvEventLocation.setVisibility(draft.location.isEmpty() ? View.GONE : View.VISIBLE);
        holder.tvReminder.setText(reminderLabel(event));

        holder.btnEdit.setOnClickListener(v ->
                listener.onEditClick(event));

        holder.btnDelete.setOnClickListener(v ->
                listener.onDeleteClick(event));
    }

    private String reminderLabel(Event event) {
        if (event.reminderStatus == null) {
            return "Reminders off";
        }
        switch (event.reminderStatus) {
            case Reminder.BLOCKED:
                return "Reminder blocked by notification settings";
            case Reminder.SENT:
                return "Reminder posted";
            case Reminder.EXPIRED:
                return "Reminder expired";
            default:
                return "Reminder requested for about "
                        + EventTimes.format(event.details.reminderTime(), event.details.zone);
        }
    }
}
