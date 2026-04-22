package my.edu.utar.studyspark.adapter;

import android.graphics.Color;
import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.List;

import my.edu.utar.studyspark.R;
import my.edu.utar.studyspark.model.Task;

public class TaskAdapter extends RecyclerView.Adapter<TaskAdapter.TaskViewHolder> {

    public interface OnTaskActionListener {
        void onEdit(Task task);
        void onDelete(Task task);
        void onToggleDone(Task task, boolean isDone);
    }

    private final List<Task> taskList;
    private final OnTaskActionListener listener;

    public TaskAdapter(List<Task> taskList, OnTaskActionListener listener) {
        this.taskList = taskList;
        this.listener = listener;
    }

    @NonNull
    @Override
    public TaskViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_task, parent, false);
        return new TaskViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull TaskViewHolder holder, int position) {
        Task task = taskList.get(position);

        holder.tvTitle.setText(task.getTitle());
        holder.tvSubject.setText(task.getSubject());
        holder.tvDueDate.setText("Due: " + task.getDueDate());
        holder.tvPriority.setText(task.getPriority());

        // Priority badge colour
        switch (task.getPriority()) {
            case "High":
                holder.tvPriority.setBackgroundColor(Color.parseColor("#FFCDD2")); // light red
                holder.tvPriority.setTextColor(Color.parseColor("#C62828"));
                break;
            case "Medium":
                holder.tvPriority.setBackgroundColor(Color.parseColor("#FFF9C4")); // light yellow
                holder.tvPriority.setTextColor(Color.parseColor("#F57F17"));
                break;
            default: // Low
                holder.tvPriority.setBackgroundColor(Color.parseColor("#C8E6C9")); // light green
                holder.tvPriority.setTextColor(Color.parseColor("#2E7D32"));
                break;
        }

        // Done checkbox – remove listener before setting checked to avoid loop
        holder.cbDone.setOnCheckedChangeListener(null);
        holder.cbDone.setChecked(task.isDone());

        // Strike-through when done
        if (task.isDone()) {
            holder.tvTitle.setPaintFlags(
                    holder.tvTitle.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            holder.tvTitle.setTextColor(Color.GRAY);
        } else {
            holder.tvTitle.setPaintFlags(
                    holder.tvTitle.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
            holder.tvTitle.setTextColor(Color.parseColor("#212121"));
        }

        holder.cbDone.setOnCheckedChangeListener((btn, isChecked) ->
                listener.onToggleDone(task, isChecked));

        holder.btnEdit.setOnClickListener(v -> listener.onEdit(task));
        holder.btnDelete.setOnClickListener(v -> listener.onDelete(task));
    }

    @Override
    public int getItemCount() { return taskList.size(); }

    static class TaskViewHolder extends RecyclerView.ViewHolder {
        CheckBox   cbDone;
        TextView   tvTitle, tvSubject, tvDueDate, tvPriority;
        ImageButton btnEdit, btnDelete;

        TaskViewHolder(@NonNull View itemView) {
            super(itemView);
            cbDone      = itemView.findViewById(R.id.cbDone);
            tvTitle     = itemView.findViewById(R.id.tvTaskTitle);
            tvSubject   = itemView.findViewById(R.id.tvTaskSubject);
            tvDueDate   = itemView.findViewById(R.id.tvTaskDueDate);
            tvPriority  = itemView.findViewById(R.id.tvTaskPriority);
            btnEdit     = itemView.findViewById(R.id.btnEditTask);
            btnDelete   = itemView.findViewById(R.id.btnDeleteTask);
        }
    }
}
