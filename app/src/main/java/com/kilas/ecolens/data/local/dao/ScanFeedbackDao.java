package com.kilas.ecolens.data.local.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import com.kilas.ecolens.data.local.entity.ScanFeedbackEntity;

@Dao
public interface ScanFeedbackDao {
    @Insert
    long insertFeedback(ScanFeedbackEntity feedback);

    @Query("DELETE FROM scan_feedback")
    void deleteAll();
}
