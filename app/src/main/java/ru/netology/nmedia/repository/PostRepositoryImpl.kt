package ru.netology.nmedia.repository

import android.content.Context
import androidx.paging.ExperimentalPagingApi
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.TerminalSeparatorType
import androidx.paging.insertSeparators
import androidx.paging.map
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import ru.netology.nmedia.R
import ru.netology.nmedia.api.ApiService
import ru.netology.nmedia.dao.PostDao
import ru.netology.nmedia.dao.PostRemoteKeyDao
import ru.netology.nmedia.db.AppDb
import ru.netology.nmedia.dto.Attachment
import ru.netology.nmedia.dto.DateSeparator
import ru.netology.nmedia.dto.FeedItem
import ru.netology.nmedia.dto.Media
import ru.netology.nmedia.dto.MediaUpload
import ru.netology.nmedia.dto.Post
import ru.netology.nmedia.entity.PostEntity
import ru.netology.nmedia.enumeration.AttachmentType
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PostRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val postDao: PostDao,
    private val apiService: ApiService,
    postRemoteKeyDao: PostRemoteKeyDao,
    addDb: AppDb,
) : PostRepository {

    @OptIn(ExperimentalPagingApi::class)
    override val data: Flow<PagingData<FeedItem>> = Pager(
        config = PagingConfig(pageSize = 5, enablePlaceholders = false),
        pagingSourceFactory = postDao::pagingSource,
        remoteMediator = PostRemoteMediator(
            service = apiService,
            postDao = postDao,
            postRemoteKeyDao = postRemoteKeyDao,
            addDb = addDb,
        )
    ).flow.map { pagingData ->
        pagingData
            .map(PostEntity::toDto)
            .insertSeparators(TerminalSeparatorType.SOURCE_COMPLETE) { before, after ->
                val post = after as? Post ?: return@insertSeparators null
                val p = period(post.published)
                if (before == null) {
                    return@insertSeparators separator(p)
                }
                val beforePost = before as? Post ?: return@insertSeparators null
                if (period(beforePost.published) != p) {
                    separator(p)
                } else {
                    null
                }
            }
    }

    private fun period(published: Long): Int {
        val now = System.currentTimeMillis() / 1000
        val diff = now - published
        val day = 86_400L
        return when {
            diff < day -> 0
            diff < day * 2 -> 1
            else -> 2
        }
    }

    private fun separator(period: Int) = when (period) {
        0 -> DateSeparator(-1, context.getString(R.string.separator_today))
        1 -> DateSeparator(-2, context.getString(R.string.separator_yesterday))
        else -> DateSeparator(-3, context.getString(R.string.separator_last_week))
    }

    override suspend fun getAll() = Unit

    override fun getNewerCount(id: Long): Flow<Int> = emptyFlow()

    override suspend fun save(post: Post, upload: MediaUpload?) {
        val withPhoto = if (upload != null) {
            post.copy(attachment = Attachment(upload.file.absolutePath, AttachmentType.IMAGE))
        } else {
            post
        }
        val toSave = if (withPhoto.id == 0L) {
            withPhoto.copy(published = System.currentTimeMillis() / 1000)
        } else {
            withPhoto
        }
        postDao.insert(PostEntity.fromDto(toSave))
    }

    override suspend fun removeById(id: Long) {
        postDao.removeById(id)
    }

    override suspend fun likeById(id: Long) {
        val post = postDao.getById(id) ?: return
        val liked = !post.likedByMe
        postDao.insert(
            post.copy(
                likedByMe = liked,
                likes = post.likes + if (liked) 1 else -1,
            )
        )
    }

    override suspend fun upload(upload: MediaUpload): Media =
        Media(upload.file.absolutePath)
}
