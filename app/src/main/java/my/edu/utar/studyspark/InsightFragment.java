package my.edu.utar.studyspark;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import my.edu.utar.studyspark.db.DatabaseHelper;
import my.edu.utar.studyspark.model.Task;

public class InsightFragment extends Fragment {

    private final SimpleDateFormat storageDateFormat =
            new SimpleDateFormat("yyyy-MM-dd", Locale.getDefault());
    private final SimpleDateFormat shortDateFormat =
            new SimpleDateFormat("MMM d", Locale.getDefault());

    private DatabaseHelper dbHelper;
    private String currentUsername;

    private TextView tvInsightSummary;
    private TextView tvCompletionRate;
    private TextView tvTotalTasks;
    private TextView tvFocusSubject;
    private TextView tvNextDue;
    private TextView tvChartCaption;
    private TextView tvDoneValue;
    private TextView tvPendingValue;
    private TextView tvHighValue;
    private TextView tvOverdueValue;
    private TextView tvInsightMessage;
    private TextView tvNextCheckpointTitle;
    private TextView tvNextCheckpointBody;

    private View viewDoneBar;
    private View viewPendingBar;
    private View viewHighBar;
    private View viewOverdueBar;

    public InsightFragment() {
        // Required empty public constructor
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_insight, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        SharedPreferences prefs = requireActivity()
                .getSharedPreferences("StudySparkPrefs", Context.MODE_PRIVATE);
        currentUsername = prefs.getString("username", "guest");
        dbHelper = new DatabaseHelper(requireContext());

        tvInsightSummary = view.findViewById(R.id.tvInsightSummary);
        tvCompletionRate = view.findViewById(R.id.tvCompletionRate);
        tvTotalTasks = view.findViewById(R.id.tvTotalTasks);
        tvFocusSubject = view.findViewById(R.id.tvFocusSubject);
        tvNextDue = view.findViewById(R.id.tvNextDue);
        tvChartCaption = view.findViewById(R.id.tvChartCaption);
        tvDoneValue = view.findViewById(R.id.tvDoneValue);
        tvPendingValue = view.findViewById(R.id.tvPendingValue);
        tvHighValue = view.findViewById(R.id.tvHighValue);
        tvOverdueValue = view.findViewById(R.id.tvOverdueValue);
        tvInsightMessage = view.findViewById(R.id.tvInsightMessage);
        tvNextCheckpointTitle = view.findViewById(R.id.tvNextCheckpointTitle);
        tvNextCheckpointBody = view.findViewById(R.id.tvNextCheckpointBody);

        viewDoneBar = view.findViewById(R.id.viewDoneBar);
        viewPendingBar = view.findViewById(R.id.viewPendingBar);
        viewHighBar = view.findViewById(R.id.viewHighBar);
        viewOverdueBar = view.findViewById(R.id.viewOverdueBar);
    }

    @Override
    public void onResume() {
        super.onResume();
        bindInsights();
    }

    private void bindInsights() {
        List<Task> tasks = dbHelper.getTasksByUser(currentUsername);
        InsightData insightData = buildInsightData(tasks);

        tvInsightSummary.setText(buildSummary(insightData));
        tvCompletionRate.setText(insightData.totalTasks == 0
                ? "0%"
                : insightData.completionRate + "%");
        tvTotalTasks.setText(String.valueOf(insightData.totalTasks));
        tvFocusSubject.setText(insightData.focusSubject);
        tvNextDue.setText(insightData.nextDueShort);
        tvChartCaption.setText(buildChartCaption(insightData));
        tvInsightMessage.setText(buildRecommendation(insightData));
        tvNextCheckpointTitle.setText(buildCheckpointTitle(insightData));
        tvNextCheckpointBody.setText(buildCheckpointBody(insightData));

        updateBar(viewDoneBar, tvDoneValue, insightData.completedTasks, insightData.totalTasks);
        updateBar(viewPendingBar, tvPendingValue, insightData.pendingTasks, insightData.totalTasks);
        updateBar(viewHighBar, tvHighValue, insightData.urgentTasks, insightData.totalTasks);
        updateBar(viewOverdueBar, tvOverdueValue, insightData.overdueTasks, insightData.totalTasks);
    }

    private InsightData buildInsightData(List<Task> tasks) {
        InsightData data = new InsightData();
        data.totalTasks = tasks.size();

        String today = storageDateFormat.format(new Date());
        Calendar urgentDeadlineCalendar = Calendar.getInstance();
        urgentDeadlineCalendar.setTime(new Date());
        urgentDeadlineCalendar.add(Calendar.DAY_OF_YEAR, 3);
        String urgentDeadline = storageDateFormat.format(urgentDeadlineCalendar.getTime());
        Map<String, Integer> focusCounter = new HashMap<>();
        String focusDueDate = null;
        int focusPriorityRank = Integer.MAX_VALUE;

        for (Task task : tasks) {
            boolean isDone = task.isDone();
            if (isDone) {
                data.completedTasks++;
            } else {
                data.pendingTasks++;

                String subject = task.getSubject();
                if (TextUtils.isEmpty(subject)) {
                    subject = "General";
                }
                focusCounter.put(subject, focusCounter.getOrDefault(subject, 0) + 1);

                String dueDate = task.getDueDate();
                if (!TextUtils.isEmpty(dueDate)) {
                    if (dueDate.compareTo(today) < 0) {
                        data.overdueTasks++;
                    } else if (dueDate.compareTo(urgentDeadline) <= 0) {
                        data.urgentTasks++;
                    }

                    if (data.nextDueDate == null || dueDate.compareTo(data.nextDueDate) < 0) {
                        data.nextDueDate = dueDate;
                        data.nextDueTitle = task.getTitle();
                    }

                    int priorityRank = getPriorityRank(task.getPriority());
                    if (shouldReplaceFocusSubject(
                            dueDate,
                            priorityRank,
                            subject,
                            focusDueDate,
                            focusPriorityRank,
                            data.focusSubject)) {
                        data.focusSubject = subject;
                        focusDueDate = dueDate;
                        focusPriorityRank = priorityRank;
                    }
                }
            }
        }

        data.completionRate = data.totalTasks == 0
                ? 0
                : Math.round((data.completedTasks * 100f) / data.totalTasks);

        for (Map.Entry<String, Integer> entry : focusCounter.entrySet()) {
            String subject = entry.getKey();
            int subjectCount = entry.getValue();

            if (TextUtils.isEmpty(data.focusSubject)
                    && (subjectCount > data.focusSubjectCount
                    || (subjectCount == data.focusSubjectCount
                    && isAlphabeticallyEarlier(subject, data.focusSubject)))) {
                data.focusSubject = subject;
                data.focusSubjectCount = subjectCount;
            }
        }

        if (TextUtils.isEmpty(data.focusSubject)) {
            data.focusSubject = "Balanced";
            data.focusSubjectCount = 0;
        } else {
            data.focusSubjectCount = focusCounter.getOrDefault(data.focusSubject, 0);
        }

        data.nextDueShort = data.nextDueDate == null
                ? "Clear"
                : formatShortDate(data.nextDueDate);

        return data;
    }

    private String buildSummary(InsightData data) {
        if (data.totalTasks == 0) {
            return "No study data yet. Add tasks in Plan and this dashboard will start tracking your momentum.";
        }

        if (data.overdueTasks > 0) {
            return data.totalTasks + " tasks tracked. "
                    + data.pendingTasks + " still active, including "
                    + formatCount(data.overdueTasks, "overdue task") + ".";
        }

        return data.totalTasks + " tasks tracked. "
                + data.completedTasks + " completed and "
                + data.pendingTasks + " still in progress.";
    }

    private String buildChartCaption(InsightData data) {
        if (data.totalTasks == 0) {
            return "Once tasks are added, this section will split the full study plan into progress and risk.";
        }

        return "Progress tracks what has been finished versus what is still open, while Risk highlights tasks due within 3 days and already overdue work.";
    }

    private String buildRecommendation(InsightData data) {
        if (data.totalTasks == 0) {
            return "Start by adding a few study tasks in the Plan tab. After that, Insight will surface your workload, deadlines and priority pressure automatically.";
        }

        if (data.overdueTasks > 0) {
            return "Deadlines are slipping. Clear "
                    + formatCount(data.overdueTasks, "overdue task")
                    + " first, then move straight into your next due item to recover your pace.";
        }

        if (data.urgentTasks > 0) {
            return "Your schedule is getting tight. You still have "
                    + formatCount(data.urgentTasks, "task due within 3 days")
                    + ", so block time for those before less time-sensitive work.";
        }

        if (data.completionRate >= 80) {
            return "Strong momentum. Your completion rate is high, so keep protecting the same study rhythm and use the next free slot for revision or practice questions.";
        }

        if (data.nextDueTitle != null) {
            return "You are on track, but consistency can improve. Break "
                    + data.nextDueTitle
                    + " into a small next action and finish it before your other pending tasks stack up.";
        }

        return "Your current workload is manageable. Keep balancing subjects and checking tasks off in smaller batches to raise your completion rate.";
    }

    private String buildCheckpointTitle(InsightData data) {
        if (data.nextDueTitle == null) {
            return "Upcoming checkpoint: no pending deadlines";
        }

        return "Upcoming checkpoint: " + data.nextDueTitle;
    }

    private String buildCheckpointBody(InsightData data) {
        if (data.totalTasks == 0) {
            return "Use this page after adding tasks to see what needs focus first.";
        }

        if (data.nextDueDate == null) {
            return "Everything currently tracked is complete. Add the next study block when you are ready.";
        }

        String focusLine;
        if (data.focusSubjectCount > 0) {
            focusLine = "Main workload sits in "
                    + data.focusSubject
                    + " ("
                    + formatCount(data.focusSubjectCount, "open task")
                    + ").";
        } else {
            focusLine = "Your remaining workload is spread quite evenly.";
        }

        return data.nextDueTitle + " is due on "
                + formatFullDate(data.nextDueDate)
                + ". " + focusLine;
    }

    private void updateBar(View bar, TextView valueView, int value, int totalTasks) {
        valueView.setText(String.valueOf(value));

        int chartHeight = dpToPx(150);
        int newHeight = totalTasks == 0
                ? 0
                : Math.round((value / (float) totalTasks) * chartHeight);

        ViewGroup.LayoutParams layoutParams = bar.getLayoutParams();
        layoutParams.height = newHeight;
        bar.setLayoutParams(layoutParams);
    }

    private int dpToPx(int dp) {
        float density = requireContext().getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }

    private String formatShortDate(String rawDate) {
        Date date = parseDate(rawDate);
        return date == null ? rawDate : shortDateFormat.format(date);
    }

    private String formatFullDate(String rawDate) {
        Date date = parseDate(rawDate);
        if (date == null) {
            return rawDate;
        }
        return new SimpleDateFormat("d MMM yyyy", Locale.getDefault()).format(date);
    }

    @Nullable
    private Date parseDate(String rawDate) {
        try {
            return storageDateFormat.parse(rawDate);
        } catch (ParseException e) {
            return null;
        }
    }

    private String formatCount(int count, String singular) {
        return count + " " + singular + (count == 1 ? "" : "s");
    }

    private int getPriorityRank(@Nullable String priority) {
        if ("High".equalsIgnoreCase(priority)) {
            return 0;
        }
        if ("Medium".equalsIgnoreCase(priority)) {
            return 1;
        }
        if ("Low".equalsIgnoreCase(priority)) {
            return 2;
        }
        return 3;
    }

    private boolean shouldReplaceFocusSubject(@NonNull String candidateDueDate,
                                              int candidatePriorityRank,
                                              @NonNull String candidateSubject,
                                              @Nullable String currentDueDate,
                                              int currentPriorityRank,
                                              @Nullable String currentSubject) {
        if (TextUtils.isEmpty(currentSubject)) {
            return true;
        }

        int dateComparison = candidateDueDate.compareTo(currentDueDate);
        if (dateComparison != 0) {
            return dateComparison < 0;
        }

        if (candidatePriorityRank != currentPriorityRank) {
            return candidatePriorityRank < currentPriorityRank;
        }

        return isAlphabeticallyEarlier(candidateSubject, currentSubject);
    }

    private boolean isAlphabeticallyEarlier(@NonNull String candidateSubject,
                                            @Nullable String currentSubject) {
        if (TextUtils.isEmpty(currentSubject)) {
            return true;
        }
        return candidateSubject.compareToIgnoreCase(currentSubject) < 0;
    }

    private static final class InsightData {
        int totalTasks;
        int completedTasks;
        int pendingTasks;
        int urgentTasks;
        int overdueTasks;
        int completionRate;
        int focusSubjectCount;
        String focusSubject;
        String nextDueTitle;
        String nextDueDate;
        String nextDueShort;
    }
}
