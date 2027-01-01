package com.example.a_nvr

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

/** All media queries are scoped by the immutable camera UUID. */
@Dao
internal interface RecorderDao {
    @Query("SELECT * FROM recorder_policy WHERE cameraId = :cameraId LIMIT 1")
    fun policy(cameraId: String): RecorderPolicyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun savePolicy(policy: RecorderPolicyEntity)

    @Query("SELECT * FROM recorder_intent WHERE cameraId = :cameraId LIMIT 1")
    fun intent(cameraId: String): RecorderIntentEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertIntent(intent: RecorderIntentEntity)

    @Query("UPDATE recorder_intent SET desired = :desired, state = :state, " +
        "activeSessionId = :sessionId, lastErrorCode = :errorCode, updatedUtc = :now " +
        "WHERE cameraId = :cameraId")
    fun updateIntent(cameraId: String, desired: Boolean, state: String,
        sessionId: String?, errorCode: String?, now: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertSession(session: RecordingSessionEntity)

    @Query("SELECT * FROM recording_session WHERE cameraId = :cameraId AND id = :sessionId LIMIT 1")
    fun session(cameraId: String, sessionId: String): RecordingSessionEntity?

    @Query("SELECT * FROM recording_session WHERE cameraId = :cameraId " +
        "ORDER BY startedUtc DESC, id DESC LIMIT 1")
    fun latestSession(cameraId: String): RecordingSessionEntity?

    @Query("UPDATE recording_session SET state = :state, endedUtc = :endedUtc, " +
        "lastCheckpointUtc = :checkpointUtc, lastDurableEndUtc = :durableEndUtc, " +
        "errorCode = :errorCode WHERE cameraId = :cameraId AND id = :sessionId")
    fun finishSession(cameraId: String, sessionId: String, state: String,
        endedUtc: Long, checkpointUtc: Long?, durableEndUtc: Long?, errorCode: String?): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertSegment(segment: RecordingSegmentEntity)

    @Query("SELECT * FROM recording_segment WHERE cameraId = :cameraId AND id = :segmentId LIMIT 1")
    fun segment(cameraId: String, segmentId: String): RecordingSegmentEntity?

    @Query("SELECT COUNT(*) FROM recording_segment WHERE cameraId = :cameraId " +
        "AND relativePath = :path")
    fun pathCount(cameraId: String, path: String): Int

    @Query("SELECT * FROM recording_segment WHERE cameraId = :cameraId " +
        "AND state IN ('READY', 'RECOVERED') " +
        "ORDER BY startUtc DESC, id DESC LIMIT 1")
    fun newestReadySegment(cameraId: String): RecordingSegmentEntity?

    @Query("SELECT * FROM recording_segment WHERE cameraId = :cameraId " +
        "AND state IN ('READY', 'RECOVERED') AND " +
        "(:beforeStartUtc IS NULL OR startUtc < :beforeStartUtc OR " +
        "(startUtc = :beforeStartUtc AND id < :beforeId)) " +
        "ORDER BY startUtc DESC, id DESC LIMIT :limit")
    fun readySegmentsPage(cameraId: String, beforeStartUtc: Long?,
        beforeId: String?, limit: Int): List<RecordingSegmentEntity>

    @Query("SELECT * FROM recording_segment WHERE cameraId = :cameraId " +
        "AND state IN ('READY', 'RECOVERED') " +
        "AND startUtc < :toUtc AND endUtc > :fromUtc " +
        "AND (:beforeStartUtc IS NULL OR startUtc < :beforeStartUtc OR " +
        "(startUtc = :beforeStartUtc AND id < :beforeId)) " +
        "ORDER BY startUtc DESC, id DESC LIMIT :limit")
    fun readySegmentsInWindow(cameraId: String, fromUtc: Long, toUtc: Long,
        beforeStartUtc: Long?, beforeId: String?, limit: Int): List<RecordingSegmentEntity>

    @Query("UPDATE recording_segment SET state = 'FINALIZING', startUtc = :startUtc, endUtc = :endUtc, " +
        "durationMs = :durationMs, byteSize = :byteSize WHERE cameraId = :cameraId " +
        "AND id = :segmentId AND state = 'WRITING'")
    fun markFinalizing(cameraId: String, segmentId: String, startUtc: Long, endUtc: Long,
        durationMs: Long, byteSize: Long): Int

    @Query("UPDATE recording_segment SET state = 'READY', relativePath = :relativePath " +
        "WHERE cameraId = :cameraId AND id = :segmentId AND state = 'FINALIZING'")
    fun markReady(cameraId: String, segmentId: String, relativePath: String): Int

    @Query("UPDATE recording_segment SET state = 'RECOVERED', relativePath = :relativePath, " +
        "recoveryNote = 'VALIDATED_AFTER_INTERRUPTION' WHERE cameraId = :cameraId " +
        "AND id = :segmentId AND state = 'FINALIZING'")
    fun markRecovered(cameraId: String, segmentId: String, relativePath: String): Int

    @Query("UPDATE recording_segment SET state = 'QUARANTINED', byteSize = :byteSize, " +
        "recoveryNote = :reason WHERE cameraId = :cameraId AND id = :segmentId " +
        "AND state IN ('WRITING', 'FINALIZING')")
    fun quarantine(cameraId: String, segmentId: String, byteSize: Long, reason: String): Int

    @Query("SELECT * FROM recording_segment WHERE cameraId = :cameraId " +
        "AND state IN ('WRITING', 'FINALIZING', 'DELETING') ORDER BY startUtc ASC, id ASC LIMIT :limit")
    fun unsettledSegments(cameraId: String, limit: Int): List<RecordingSegmentEntity>

    @Query("SELECT * FROM recording_segment WHERE cameraId = :cameraId " +
        "AND state = 'DELETING' ORDER BY startUtc ASC, id ASC LIMIT :limit")
    fun deleting(cameraId: String, limit: Int): List<RecordingSegmentEntity>

    @Query("SELECT COALESCE(SUM(byteSize), 0) FROM recording_segment WHERE cameraId = :cameraId " +
        "AND state IN ('READY', 'RECOVERED', 'QUARANTINED', 'WRITING', 'FINALIZING', 'DELETING')")
    fun ownedBytes(cameraId: String): Long

    @Query("SELECT * FROM recording_segment WHERE cameraId = :cameraId " +
        "AND state IN ('READY', 'RECOVERED') AND pinned = 0 " +
        "ORDER BY startUtc ASC, id ASC LIMIT :limit")
    fun oldestReclaimable(cameraId: String, limit: Int): List<RecordingSegmentEntity>

    @Query("SELECT * FROM recording_segment WHERE cameraId = :cameraId " +
        "AND state IN ('READY', 'RECOVERED') AND pinned = 0 AND endUtc < :cutoffUtc " +
        "ORDER BY endUtc ASC, id ASC LIMIT :limit")
    fun oldestExpired(cameraId: String, cutoffUtc: Long,
        limit: Int): List<RecordingSegmentEntity>

    @Query("UPDATE recording_segment SET state = 'DELETING' WHERE cameraId = :cameraId " +
        "AND id = :segmentId AND state IN ('READY', 'RECOVERED') AND pinned = 0")
    fun markDeleting(cameraId: String, segmentId: String): Int

    @Query("UPDATE recording_segment SET pinned = :pinned WHERE cameraId = :cameraId " +
        "AND id = :segmentId AND state IN ('READY', 'RECOVERED')")
    fun setPinned(cameraId: String, segmentId: String, pinned: Boolean): Int

    @Query("UPDATE recording_segment SET state = 'MISSING', byteSize = 0, " +
        "recoveryNote = 'FILE_NOT_FOUND' WHERE cameraId = :cameraId AND id = :segmentId " +
        "AND state IN ('READY', 'RECOVERED')")
    fun markMissing(cameraId: String, segmentId: String): Int

    @Query("UPDATE recording_segment SET state = 'DELETED', byteSize = 0 " +
        "WHERE cameraId = :cameraId AND id = :segmentId AND state = 'DELETING'")
    fun markDeleted(cameraId: String, segmentId: String): Int

    @Query("SELECT COUNT(*) FROM recording_segment WHERE cameraId = :cameraId " +
        "AND state IN ('READY', 'RECOVERED')")
    fun readyCount(cameraId: String): Int

    @Query("SELECT COUNT(*) FROM recording_segment WHERE cameraId = :cameraId " +
        "AND state != 'DELETED'")
    fun remainingRecordCount(cameraId: String): Int

    @Query("SELECT COUNT(*) FROM recording_segment WHERE cameraId = :cameraId " +
        "AND state = 'DELETED'")
    fun deletedCount(cameraId: String): Int

    @Query("UPDATE recorder_intent SET state = :state, lastCheckpointUtc = :checkpointUtc, " +
        "lastDurableEndUtc = :durableEndUtc, lastErrorCode = :errorCode, updatedUtc = :now " +
        "WHERE cameraId = :cameraId")
    fun checkpoint(cameraId: String, state: String, checkpointUtc: Long?,
        durableEndUtc: Long?, errorCode: String?, now: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertGap(gap: RecordingGapEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    fun insertBoundary(boundary: RecordingBoundaryEntity)

    @Query("SELECT COUNT(*) FROM recording_boundary WHERE cameraId = :cameraId " +
        "AND sessionId = :sessionId AND decision = 'CONTIGUOUS'")
    fun contiguousBoundaries(cameraId: String, sessionId: String): Int

    @Query("SELECT COUNT(*) FROM recording_boundary WHERE cameraId = :cameraId " +
        "AND sessionId = :sessionId AND decision = 'DISCONTINUITY'")
    fun discontinuousBoundaries(cameraId: String, sessionId: String): Int

    @Query("SELECT MAX(sourceDtsDeltaUs) FROM recording_boundary WHERE " +
        "cameraId = :cameraId AND sessionId = :sessionId AND sourceDtsDeltaUs >= 0")
    fun largestBoundaryDeltaUs(cameraId: String, sessionId: String): Long?

    @Query("SELECT COUNT(*) FROM recording_gap WHERE cameraId = :cameraId " +
        "AND sessionId = :sessionId AND reason = 'RECONNECT'")
    fun reconnectGapCount(cameraId: String, sessionId: String): Int

    @Query("SELECT * FROM recording_gap WHERE cameraId = :cameraId AND " +
        "(:beforeStartUtc IS NULL OR startUtc < :beforeStartUtc OR " +
        "(startUtc = :beforeStartUtc AND id < :beforeId)) " +
        "ORDER BY startUtc DESC, id DESC LIMIT :limit")
    fun gapsPage(cameraId: String, beforeStartUtc: Long?, beforeId: String?,
        limit: Int): List<RecordingGapEntity>

    @Query("SELECT * FROM recording_gap WHERE cameraId = :cameraId AND sessionId = :sessionId " +
        "AND endUtc IS NULL ORDER BY startUtc DESC LIMIT 1")
    fun openGap(cameraId: String, sessionId: String): RecordingGapEntity?

    @Query("UPDATE recording_gap SET endUtc = :endUtc WHERE cameraId = :cameraId " +
        "AND id = :gapId AND endUtc IS NULL")
    fun closeGap(cameraId: String, gapId: String, endUtc: Long): Int
}
