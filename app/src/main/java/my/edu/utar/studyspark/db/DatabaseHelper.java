package my.edu.utar.studyspark.db;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

import my.edu.utar.studyspark.model.Task;

public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "studyspark.db";
    private static final int DATABASE_VERSION = 4;

    // users table
    public static final String TABLE_USERS = "users";
    public static final String COL_ID = "id";
    public static final String COL_USERNAME = "username";
    public static final String COL_EMAIL = "email";
    public static final String COL_PASSWORD = "password";

    // tasks table
    public static final String TABLE_TASKS = "tasks";
    public static final String TASK_ID = "task_id";
    public static final String TASK_TITLE = "title";
    public static final String TASK_SUBJECT = "subject";
    public static final String TASK_DUE_DATE = "due_date";
    public static final String TASK_PRIORITY = "priority";
    public static final String TASK_IS_DONE = "is_done";
    public static final String TASK_USERNAME = "username";
    public static final String TASK_GOOGLE_EVENT_ID = "google_event_id";
    public static final String TASK_GOOGLE_SYNCED = "google_synced";

    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String createUsers = "CREATE TABLE " + TABLE_USERS + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_USERNAME + " TEXT UNIQUE, "
                + COL_EMAIL + " TEXT UNIQUE, "
                + COL_PASSWORD + " TEXT)";
        db.execSQL(createUsers);

        String createTasks = "CREATE TABLE " + TABLE_TASKS + " ("
                + TASK_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + TASK_TITLE + " TEXT NOT NULL, "
                + TASK_SUBJECT + " TEXT, "
                + TASK_DUE_DATE + " TEXT, "
                + TASK_PRIORITY + " TEXT DEFAULT 'Medium', "
                + TASK_IS_DONE + " INTEGER DEFAULT 0, "
                + TASK_USERNAME + " TEXT, "
                + TASK_GOOGLE_EVENT_ID + " TEXT, "
                + TASK_GOOGLE_SYNCED + " INTEGER DEFAULT 0)";
        db.execSQL(createTasks);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            String createTasks = "CREATE TABLE IF NOT EXISTS " + TABLE_TASKS + " ("
                    + TASK_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + TASK_TITLE + " TEXT NOT NULL, "
                    + TASK_SUBJECT + " TEXT, "
                    + TASK_DUE_DATE + " TEXT, "
                    + TASK_PRIORITY + " TEXT DEFAULT 'Medium', "
                    + TASK_IS_DONE + " INTEGER DEFAULT 0, "
                    + TASK_USERNAME + " TEXT)";
            db.execSQL(createTasks);
        }

        if (oldVersion < 3) {
            try {
                db.execSQL("ALTER TABLE " + TABLE_TASKS + " ADD COLUMN " + TASK_GOOGLE_EVENT_ID + " TEXT");
            } catch (Exception ignored) {
            }

            try {
                db.execSQL("ALTER TABLE " + TABLE_TASKS + " ADD COLUMN " + TASK_GOOGLE_SYNCED + " INTEGER DEFAULT 0");
            } catch (Exception ignored) {
            }
        }

        if (oldVersion < 4) {
            try {
                db.execSQL("ALTER TABLE " + TABLE_USERS + " ADD COLUMN " + COL_EMAIL + " TEXT");
            } catch (Exception ignored) {
            }
        }
    }

    // ---------------- USER METHODS ----------------

    public boolean registerUser(String username, String email, String password) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_USERNAME, username);
        values.put(COL_EMAIL, email.toLowerCase());
        values.put(COL_PASSWORD, password);
        long result = db.insert(TABLE_USERS, null, values);
        return result != -1;
    }

    public boolean isUsernameExists(String username) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT * FROM " + TABLE_USERS + " WHERE " + COL_USERNAME + "=?",
                new String[]{username});
        boolean exists = cursor.moveToFirst();
        cursor.close();
        return exists;
    }

    public boolean isEmailExists(String email) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT * FROM " + TABLE_USERS + " WHERE " + COL_EMAIL + "=?",
                new String[]{email.toLowerCase()});
        boolean exists = cursor.moveToFirst();
        cursor.close();
        return exists;
    }

    public boolean checkPassword(String username, String password) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT * FROM " + TABLE_USERS + " WHERE " + COL_USERNAME + "=? AND " + COL_PASSWORD + "=?",
                new String[]{username, password});
        boolean correct = cursor.moveToFirst();
        cursor.close();
        return correct;
    }

    public boolean verifyUserForPasswordReset(String username, String email) {
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.rawQuery(
                "SELECT * FROM " + TABLE_USERS + " WHERE " + COL_USERNAME + "=? AND " + COL_EMAIL + "=?",
                new String[]{username, email.toLowerCase()});
        boolean matched = cursor.moveToFirst();
        cursor.close();
        return matched;
    }

    public boolean updateUserPassword(String username, String newPassword) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_PASSWORD, newPassword);

        int rows = db.update(TABLE_USERS, values,
                COL_USERNAME + "=?", new String[]{username});
        return rows > 0;
    }

    // ---------------- TASK METHODS ----------------

    public long addTask(Task task) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(TASK_TITLE, task.getTitle());
        values.put(TASK_SUBJECT, task.getSubject());
        values.put(TASK_DUE_DATE, task.getDueDate());
        values.put(TASK_PRIORITY, task.getPriority());
        values.put(TASK_IS_DONE, task.isDone() ? 1 : 0);
        values.put(TASK_USERNAME, task.getUsername());
        values.put(TASK_GOOGLE_EVENT_ID, task.getGoogleEventId());
        values.put(TASK_GOOGLE_SYNCED, task.isGoogleSynced() ? 1 : 0);

        return db.insert(TABLE_TASKS, null, values);
    }

    public List<Task> getTasksByUser(String username) {
        List<Task> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();

        String query = "SELECT * FROM " + TABLE_TASKS
                + " WHERE " + TASK_USERNAME + " = ?"
                + " ORDER BY "
                + "CASE " + TASK_PRIORITY
                + " WHEN 'High' THEN 1"
                + " WHEN 'Medium' THEN 2"
                + " WHEN 'Low' THEN 3"
                + " ELSE 4 END ASC, "
                + TASK_DUE_DATE + " ASC";

        Cursor cursor = db.rawQuery(query, new String[]{username});
        if (cursor.moveToFirst()) {
            do {
                Task t = new Task(
                        cursor.getInt(cursor.getColumnIndexOrThrow(TASK_ID)),
                        cursor.getString(cursor.getColumnIndexOrThrow(TASK_TITLE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(TASK_SUBJECT)),
                        cursor.getString(cursor.getColumnIndexOrThrow(TASK_DUE_DATE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(TASK_PRIORITY)),
                        cursor.getInt(cursor.getColumnIndexOrThrow(TASK_IS_DONE)) == 1,
                        cursor.getString(cursor.getColumnIndexOrThrow(TASK_USERNAME)),
                        getStringSafely(cursor, TASK_GOOGLE_EVENT_ID),
                        getIntSafely(cursor, TASK_GOOGLE_SYNCED) == 1
                );
                list.add(t);
            } while (cursor.moveToNext());
        }
        cursor.close();
        return list;
    }

    public List<Task> getUnsyncedTasksByUser(String username) {
        List<Task> list = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();

        String query = "SELECT * FROM " + TABLE_TASKS
                + " WHERE " + TASK_USERNAME + " = ?"
                + " AND (" + TASK_GOOGLE_SYNCED + " = 0 OR " + TASK_GOOGLE_SYNCED + " IS NULL)";

        Cursor cursor = db.rawQuery(query, new String[]{username});
        if (cursor.moveToFirst()) {
            do {
                Task t = new Task(
                        cursor.getInt(cursor.getColumnIndexOrThrow(TASK_ID)),
                        cursor.getString(cursor.getColumnIndexOrThrow(TASK_TITLE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(TASK_SUBJECT)),
                        cursor.getString(cursor.getColumnIndexOrThrow(TASK_DUE_DATE)),
                        cursor.getString(cursor.getColumnIndexOrThrow(TASK_PRIORITY)),
                        cursor.getInt(cursor.getColumnIndexOrThrow(TASK_IS_DONE)) == 1,
                        cursor.getString(cursor.getColumnIndexOrThrow(TASK_USERNAME)),
                        getStringSafely(cursor, TASK_GOOGLE_EVENT_ID),
                        getIntSafely(cursor, TASK_GOOGLE_SYNCED) == 1
                );
                list.add(t);
            } while (cursor.moveToNext());
        }
        cursor.close();
        return list;
    }

    public boolean updateTask(Task task) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(TASK_TITLE, task.getTitle());
        values.put(TASK_SUBJECT, task.getSubject());
        values.put(TASK_DUE_DATE, task.getDueDate());
        values.put(TASK_PRIORITY, task.getPriority());
        values.put(TASK_IS_DONE, task.isDone() ? 1 : 0);
        values.put(TASK_GOOGLE_EVENT_ID, task.getGoogleEventId());
        values.put(TASK_GOOGLE_SYNCED, task.isGoogleSynced() ? 1 : 0);

        int rows = db.update(TABLE_TASKS, values,
                TASK_ID + "=?", new String[]{String.valueOf(task.getId())});
        return rows > 0;
    }

    public boolean setTaskDone(int taskId, boolean done) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(TASK_IS_DONE, done ? 1 : 0);
        int rows = db.update(TABLE_TASKS, values,
                TASK_ID + "=?", new String[]{String.valueOf(taskId)});
        return rows > 0;
    }

    public boolean deleteTask(int taskId) {
        SQLiteDatabase db = this.getWritableDatabase();
        int rows = db.delete(TABLE_TASKS,
                TASK_ID + "=?", new String[]{String.valueOf(taskId)});
        return rows > 0;
    }

    public boolean markTaskSynced(int taskId, String googleEventId) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(TASK_GOOGLE_EVENT_ID, googleEventId);
        values.put(TASK_GOOGLE_SYNCED, 1);

        int rows = db.update(TABLE_TASKS, values,
                TASK_ID + "=?", new String[]{String.valueOf(taskId)});
        return rows > 0;
    }

    private String getStringSafely(Cursor cursor, String columnName) {
        int index = cursor.getColumnIndex(columnName);
        if (index == -1) return null;
        return cursor.getString(index);
    }

    private int getIntSafely(Cursor cursor, String columnName) {
        int index = cursor.getColumnIndex(columnName);
        if (index == -1) return 0;
        return cursor.getInt(index);
    }
}