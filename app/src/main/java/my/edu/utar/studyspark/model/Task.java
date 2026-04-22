package my.edu.utar.studyspark.model;

public class Task {

    private int id;
    private String title;
    private String subject;
    private String dueDate;
    private String priority;
    private boolean done;
    private String username;

    private String googleEventId;
    private boolean googleSynced;

    public Task(int id,
                String title,
                String subject,
                String dueDate,
                String priority,
                boolean done,
                String username) {
        this(id, title, subject, dueDate, priority, done, username, null, false);
    }

    public Task(int id,
                String title,
                String subject,
                String dueDate,
                String priority,
                boolean done,
                String username,
                String googleEventId,
                boolean googleSynced) {
        this.id = id;
        this.title = title;
        this.subject = subject;
        this.dueDate = dueDate;
        this.priority = priority;
        this.done = done;
        this.username = username;
        this.googleEventId = googleEventId;
        this.googleSynced = googleSynced;
    }

    public Task(String title,
                String subject,
                String dueDate,
                String priority,
                String username) {
        this(-1, title, subject, dueDate, priority, false, username, null, false);
    }

    public int getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getSubject() {
        return subject;
    }

    public String getDueDate() {
        return dueDate;
    }

    public String getPriority() {
        return priority;
    }

    public boolean isDone() {
        return done;
    }

    public String getUsername() {
        return username;
    }

    public String getGoogleEventId() {
        return googleEventId;
    }

    public boolean isGoogleSynced() {
        return googleSynced;
    }

    public void setId(int id) {
        this.id = id;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public void setDueDate(String dueDate) {
        this.dueDate = dueDate;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    public void setDone(boolean done) {
        this.done = done;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public void setGoogleEventId(String googleEventId) {
        this.googleEventId = googleEventId;
    }

    public void setGoogleSynced(boolean googleSynced) {
        this.googleSynced = googleSynced;
    }
}