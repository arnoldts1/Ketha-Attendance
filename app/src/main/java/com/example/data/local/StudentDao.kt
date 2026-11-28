package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface StudentDao {
    @Query("SELECT * FROM students ORDER BY studentClass ASC, name ASC")
    fun getAllStudents(): Flow<List<StudentEntity>>

    @Query("""
        SELECT * FROM students 
        WHERE rfid = :rfid 
           OR UPPER(rfid) = UPPER(:rfid)
           OR UPPER(REPLACE(rfid, ':', '')) = UPPER(REPLACE(:rfid, ':', ''))
           OR UPPER(REPLACE(REPLACE(rfid, '-', ''), ' ', '')) = UPPER(REPLACE(REPLACE(:rfid, '-', ''), ' ', ''))
        LIMIT 1
    """)
    suspend fun getStudentByRfid(rfid: String): StudentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStudent(student: StudentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStudents(students: List<StudentEntity>)

    @androidx.room.Update
    suspend fun updateStudent(student: StudentEntity)

    @Query("UPDATE students SET name = :name, studentClass = :studentClass, parentEmail = :parentEmail, parentPhone = :parentPhone, isSyncedToSheets = 0 WHERE rfid = :rfid")
    suspend fun updateStudentDetails(rfid: String, name: String, studentClass: String, parentEmail: String, parentPhone: String)

    @Query("UPDATE students SET studentClass = :newClass WHERE rfid = :rfid")
    suspend fun updateStudentClass(rfid: String, newClass: String)

    @Query("UPDATE students SET studentClass = :newClass WHERE rfid IN (:rfids)")
    suspend fun promoteStudents(rfids: List<String>, newClass: String)

    @Query("UPDATE students SET studentClass = :newClass WHERE studentClass = :oldClass")
    suspend fun promoteClass(oldClass: String, newClass: String)

    @Query("DELETE FROM students WHERE rfid = :rfid")
    suspend fun deleteStudent(rfid: String)

    @Query("DELETE FROM students WHERE studentClass = :studentClass")
    suspend fun deleteClass(studentClass: String)

    @Query("SELECT * FROM students WHERE isSyncedToSheets = 0")
    suspend fun getUnsyncedStudents(): List<StudentEntity>

    @Query("UPDATE students SET isSyncedToSheets = 1 WHERE rfid = :rfid")
    suspend fun markStudentSynced(rfid: String)

    @Query("UPDATE students SET isSyncedToSheets = 1 WHERE rfid IN (:rfids)")
    suspend fun markStudentsSynced(rfids: List<String>)

    @Query("SELECT COUNT(*) FROM students WHERE isSyncedToSheets = 0")
    suspend fun getUnsyncedStudentCount(): Int

    @Query("SELECT COUNT(*) FROM students WHERE isSyncedToSheets = 0")
    fun getUnsyncedStudentCountFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM students")
    fun getStudentCount(): Flow<Int>

    @Query("SELECT DISTINCT studentClass FROM students ORDER BY studentClass ASC")
    fun getAllClasses(): Flow<List<String>>

    @Query("SELECT * FROM students")
    suspend fun getAllStudentsList(): List<StudentEntity>

    @Query("DELETE FROM students WHERE rfid NOT IN (:validRfids) AND isSyncedToSheets = 1")
    suspend fun deleteStudentsNotInList(validRfids: List<String>)

    @Query("SELECT * FROM students WHERE name = :name AND studentClass = :studentClass LIMIT 1")
    suspend fun findStudentByNameAndClass(name: String, studentClass: String): StudentEntity?
}
