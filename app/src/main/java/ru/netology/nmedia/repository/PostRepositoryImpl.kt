package ru.netology.nmedia.repository

import androidx.paging.ExperimentalPagingApi
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.map
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import ru.netology.nmedia.api.ApiService
import ru.netology.nmedia.dao.PostDao
import ru.netology.nmedia.dao.PostRemoteKeyDao
import ru.netology.nmedia.db.AppDb
import ru.netology.nmedia.dto.Attachment
import ru.netology.nmedia.dto.Media
import ru.netology.nmedia.dto.MediaUpload
import ru.netology.nmedia.dto.Post
import ru.netology.nmedia.entity.PostEntity
import ru.netology.nmedia.enumeration.AttachmentType
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PostRepositoryImpl @Inject constructor(
    private val postDao: PostDao,
    private val apiService: ApiService,
    postRemoteKeyDao: PostRemoteKeyDao,
    addDb: AppDb,
) : PostRepository {

    @OptIn(ExperimentalPagingApi::class)
    override val data: Flow<PagingData<Post>> = Pager(
        config = PagingConfig(pageSize = 5, enablePlaceholders = false),
        pagingSourceFactory = postDao::pagingSource,
        remoteMediator = PostRemoteMediator(
            service = apiService,
            postDao = postDao,
            postRemoteKeyDao = postRemoteKeyDao,
            addDb = addDb,
        )
    ).flow.map { it.map(PostEntity::toDto) }

    override suspend fun getAll() = Unit

    override fun getNewerCount(id: Long): Flow<Int> = emptyFlow()

    override suspend fun save(post: Post, upload: MediaUpload?) {
        val withPhoto = if (upload != null) {
            post.copy(attachment = Attachment(upload.file.absolutePath, AttachmentType.IMAGE))
        } else {
            post
        }
        val toSave = if (withPhoto.id == 0L) {
            withPhoto.copy(published = System.currentTimeMillis())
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
