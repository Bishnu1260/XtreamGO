package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CatalogDao {

    @Query("SELECT * FROM admin_catalog_items ORDER BY showFirstOnHome DESC, homePriority DESC, updatedAt DESC")
    fun observeAdminCatalog(): Flow<List<AdminCatalogEntity>>

    @Query("SELECT * FROM admin_catalog_items ORDER BY showFirstOnHome DESC, homePriority DESC, updatedAt DESC")
    suspend fun getAllAdminCatalog(): List<AdminCatalogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAdminItem(item: AdminCatalogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllAdminItems(items: List<AdminCatalogEntity>)

    @Query("DELETE FROM admin_catalog_items WHERE id = :itemId")
    suspend fun deleteAdminItem(itemId: String)

    @Query("SELECT * FROM deleted_media_ids")
    fun observeDeletedIds(): Flow<List<DeletedMediaEntity>>

    @Query("SELECT * FROM deleted_media_ids")
    suspend fun getDeletedIds(): List<DeletedMediaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun markDeleted(entity: DeletedMediaEntity)

    @Query("DELETE FROM deleted_media_ids WHERE id = :itemId")
    suspend fun unmarkDeleted(itemId: String)

    @Query("DELETE FROM deleted_media_ids")
    suspend fun clearAllDeleted()

    @Query("SELECT * FROM home_pin_overrides")
    fun observePinOverrides(): Flow<List<HomePinEntity>>

    @Query("SELECT * FROM home_pin_overrides")
    suspend fun getPinOverrides(): List<HomePinEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun setPinOverride(pin: HomePinEntity)

    @Query("DELETE FROM home_pin_overrides WHERE id = :itemId")
    suspend fun removePinOverride(itemId: String)

    @Query("SELECT * FROM admin_categories ORDER BY sortOrder ASC, createdAtMs ASC")
    fun observeCategories(): Flow<List<AdminCategoryEntity>>

    @Query("SELECT * FROM admin_categories ORDER BY sortOrder ASC, createdAtMs ASC")
    suspend fun getAllCategories(): List<AdminCategoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCategory(category: AdminCategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAllCategories(categories: List<AdminCategoryEntity>)

    @Query("DELETE FROM admin_categories WHERE id = :categoryId")
    suspend fun deleteCategory(categoryId: String)
}
