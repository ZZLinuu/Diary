package com.example.weatherforecast.ui.edit

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.weatherforecast.data.local.DiaryEntity
import com.example.weatherforecast.data.local.ProvinceCitySource
import com.example.weatherforecast.data.repository.DiaryRepository
import com.example.weatherforecast.data.repository.WeatherRepository
import com.example.weatherforecast.model.ImageSource
import com.example.weatherforecast.model.WeatherSnapshot
import com.example.weatherforecast.ui.components.CityPickerState
import com.example.weatherforecast.util.DateFormatter
import com.example.weatherforecast.util.ImageReader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/**
 * 新建与编辑共用一个 ViewModel：
 * - 新建：先落库（天气留空）→ 再补天气 → 关闭页面；
 * - 编辑：只更新用户字段，不重新取天气（天气是写那天的现场快照）。
 *
 * 保存状态机：保存/取天气期间 UI 与状态写入同时锁定；
 * 图片复制或网络校验未结束时禁止保存，且 import 结果不会写进已保存的快照。
 */
class EditViewModel(
    private val diaryId: Long?,
    private val diaryRepository: DiaryRepository,
    private val weatherRepository: WeatherRepository,
    private val provinceCitySource: ProvinceCitySource,
    private val savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val _uiState = MutableStateFlow(EditUiState(loading = diaryId != null))
    val uiState = _uiState.asStateFlow()

    private val _events = Channel<EditEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    /** 进入页面时的快照，只用于脏检查 */
    private var initialSnapshot = StateSnapshot("", DateFormatter.today(), null)

    /** 编辑模式下的原始创建时刻（不可变） */
    private var createdAt: Long = System.currentTimeMillis()

    /** 原有本地图片：保存成功后若已被替换/删除，才清理文件 */
    private var originalImageUri: String? = null
    private var originalImageSource: ImageSource? = null

    /**
     * 编辑模式下保留的天气与坐标。
     * @Update 会写整行，若不显式带回，保存一次就会把原有天气抹掉。
     */
    private var preservedWeather: WeatherSnapshot? = null
    private var preservedLatitude: Double? = null
    private var preservedLongitude: Double? = null

    /** 已成功落库：此后返回不再拦截 */
    private var saved = false
    private var leaving = false

    /** 已发起定位权限请求，等待 ActivityResult 回调，避免重复保存 */
    private var awaitingPermissionResult = false

    /** 本次编辑中新复制、还没成功随日记落库的本地图片 */
    private val pendingLocalImages = mutableSetOf<String>()

    init {
        if (diaryId != null && diaryId > 0L) {
            load(diaryId)
        } else {
            initialSnapshot = snapshotOf(_uiState.value)
            restoreDraft()
        }
    }

    private fun load(id: Long) {
        viewModelScope.launch {
            val diary = try {
                diaryRepository.getById(id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!leaving) {
                    _uiState.update { it.copy(loading = false) }
                    _events.send(EditEvent.ShowMessage("日记加载失败"))
                }
                return@launch
            }
            if (leaving) return@launch
            if (diary == null) {
                _uiState.update { it.copy(loading = false) }
                _events.send(EditEvent.ShowMessage("日记不存在"))
                return@launch
            }
            // 本地图片文件丢失或来源不完整时按"无图"处理，不展示裂图
            val imageUsable = when (diary.imageSource) {
                ImageSource.LOCAL -> diaryRepository.localImageExists(diary.imageUri)
                ImageSource.REMOTE -> !diary.imageUri.isNullOrBlank()
                null -> false
            }
            val loaded = EditUiState(
                id = diary.id,
                content = diary.content,
                diaryDate = diary.diaryDate,
                imageUri = if (imageUsable) diary.imageUri else null,
                imageSource = if (imageUsable) diary.imageSource else null,
                loading = false
            )
            createdAt = diary.createdAt
            originalImageUri = diary.imageUri
            originalImageSource = diary.imageSource
            preservedWeather = diary.usableWeather
            preservedLatitude = diary.latitude
            preservedLongitude = diary.longitude
            initialSnapshot = snapshotOf(loaded)
            _uiState.value = loaded
            restoreDraft()
        }
    }

    fun onContentChange(value: String) = updateState { it.copy(content = value) }

    /** 日期选择器给的是 UTC 毫秒，这里直接取 UTC 日历日，不再经过本地零点。 */
    fun onDateChange(datePickerUtcMillis: Long) = updateState {
        it.copy(diaryDate = DateFormatter.fromDatePickerUtcMillis(datePickerUtcMillis))
    }

    fun onImagePicked(uri: Uri) {
        val current = _uiState.value
        if (current.isInputLocked || current.isImageBusy) return
        _uiState.update { it.copy(importingImage = true, imageError = null) }
        viewModelScope.launch {
            val path = diaryRepository.importImage(uri)
            if (leaving) {
                if (path != null) diaryRepository.deleteLocalImage(path)
                return@launch
            }
            if (path == null) {
                _uiState.update {
                    it.copy(
                        importingImage = false,
                        imageError = "图片保存失败（格式不支持、无法解码或超过 20MB）"
                    )
                }
                return@launch
            }
            pendingLocalImages.add(path)
            _uiState.update { it.copy(importingImage = false) }
            updateState { it.copy(imageUri = path, imageSource = ImageSource.LOCAL, imageError = null) }
        }
    }

    /**
     * 网络图：先实际下载并校验图片边界，再更新草稿。
     * 校验期间禁止保存/换图；失败不改变当前图片，验证结果不会再写进已保存快照。
     */
    fun onRemoteImageSubmitted(url: String) {
        val current = _uiState.value
        if (current.isInputLocked || current.isImageBusy) return
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            _uiState.update { it.copy(imageError = "图片未获取") }
            return
        }
        _uiState.update { it.copy(verifyingImage = true, imageError = null) }
        viewModelScope.launch {
            val reachable = withContext(Dispatchers.IO) { isImageReachable(trimmed) }
            if (leaving) return@launch
            if (reachable) {
                updateState {
                    it.copy(
                        imageUri = trimmed,
                        imageSource = ImageSource.REMOTE,
                        verifyingImage = false,
                        imageError = null
                    )
                }
            } else {
                _uiState.update { it.copy(verifyingImage = false, imageError = "图片未获取") }
            }
        }
    }

    /** 校验真实字节流：限大小、读完关闭、解码尺寸有效且不超过像素上限。 */
    private fun isImageReachable(url: String): Boolean {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5_000
                readTimeout = 5_000
                requestMethod = "GET"
                instanceFollowRedirects = true
            }
            val code = connection.responseCode
            if (code !in 200..299) return false
            val bytes = connection.inputStream.use { ImageReader.readLimited(it) }
                ?: return false
            ImageReader.isDecodableWithinLimits(bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        } finally {
            connection?.disconnect()
        }
    }

    /** 只解除草稿引用；新复制的文件在保存成功或放弃编辑时清理，原图不会在取消时被删。 */
    fun onRemoveImage() {
        val current = _uiState.value
        if (current.isInputLocked || current.isImageBusy) return
        updateState { it.copy(imageUri = null, imageSource = null) }
    }

    fun consumeImageError() = _uiState.update { it.copy(imageError = null) }

    // ---------------- 保存 ----------------

    fun onSaveClicked() {
        val state = _uiState.value
        if (leaving) return
        if (state.isInputLocked) return
        if (state.isImageBusy) return
        // 能否创建只取决于正文：trim 后为空（含纯空格、纯换行）一律拦住
        if (state.content.trim().isEmpty()) {
            _events.trySend(EditEvent.ShowMessage("请输入正文"))
            return
        }
        if (state.id != null) {
            saveExisting(state)
            return
        }
        // 用户回填的历史日期：天气接口只有今天/明天/后天，取回来一定是错的，
        // 因此既不申请定位权限，也不取天气，直接保存。
        if (!DateFormatter.isToday(state.diaryDate)) {
            createThenFetchWeather(useLocation = false)
            return
        }
        // 新建当天：首次保存时才申请定位权限；用户拒绝过就不再弹
        if (weatherRepository.shouldAskPermission()) {
            weatherRepository.markPermissionAsked()
            awaitingPermissionResult = true
            // 先锁定，防止权限弹窗期间或回调前后重复点击产生两篇日记
            _uiState.update { it.copy(saving = true) }
            viewModelScope.launch { _events.send(EditEvent.RequestLocationPermission) }
        } else {
            createThenFetchWeather(useLocation = weatherRepository.hasPermission())
        }
    }

    fun onPermissionResult(granted: Boolean) {
        if (!awaitingPermissionResult) return
        awaitingPermissionResult = false
        createThenFetchWeather(useLocation = granted)
    }

    /** 权限被拒/定位失败后的降级：让用户选省市 */
    fun onProvinceSelected(province: String) {
        _uiState.update { current ->
            val picker = current.cityPicker ?: return@update current
            current.copy(
                cityPicker = picker.selectProvince(province) {
                    provinceCitySource.citiesOf(it)
                }
            )
        }
    }

    fun onCitySelected(city: String) {
        val id = _uiState.value.id ?: return
        if (_uiState.value.fetchingWeather) return
        _uiState.update { it.copy(cityPicker = null, fetchingWeather = true) }
        viewModelScope.launch {
            try {
                val fetch = weatherRepository.byCityName(city)
                if (fetch != null) {
                    diaryRepository.updateWeather(id, fetch.snapshot, fetch.latitude, fetch.longitude)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(fetchingWeather = false) }
                runCatching { _events.send(EditEvent.Finished) }
                return@launch
            }
            _uiState.update { it.copy(fetchingWeather = false) }
            _events.send(EditEvent.Finished)
        }
    }

    /** 省市弹窗的"返回省份" */
    fun onCityPickerBack() {
        _uiState.update { current ->
            val picker = current.cityPicker ?: return@update current
            current.copy(cityPicker = picker.backToProvinces())
        }
    }

    /** 不选城市：天气留空，日记照常保存 */
    fun onCityPickerDismissed() {
        _uiState.update { it.copy(cityPicker = null) }
        viewModelScope.launch { _events.send(EditEvent.Finished) }
    }

    private fun saveExisting(state: EditUiState) {
        val id = state.id ?: return
        _uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                diaryRepository.update(
                    DiaryEntity(
                        id = id,
                        content = state.content,
                        diaryDate = state.diaryDate,
                        createdAt = createdAt,
                        imageUri = state.imageUri,
                        imageSource = state.imageSource,
                        // 编辑不重新取天气，原快照与坐标原样带回
                        weather = preservedWeather,
                        latitude = preservedLatitude,
                        longitude = preservedLongitude
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(saving = false) }
                _events.send(EditEvent.ShowMessage("保存失败，请重试"))
                return@launch
            }
            saved = true
            finalizePendingImages(state.imageUri)
            cleanupReplacedImage(state)
            clearDraft()
            _uiState.update { it.copy(saving = false, dirty = false) }
            _events.send(EditEvent.Finished)
        }
    }

    private fun createThenFetchWeather(useLocation: Boolean) {
        val state = _uiState.value
        _uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
            val newId = try {
                diaryRepository.create(
                    DiaryEntity(
                        content = state.content,
                        diaryDate = state.diaryDate,
                        createdAt = System.currentTimeMillis(),
                        imageUri = state.imageUri,
                        imageSource = state.imageSource,
                        weather = null
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update { it.copy(saving = false) }
                _events.send(EditEvent.ShowMessage("保存失败，请重试"))
                return@launch
            }
            // 到这里日记已经在库里了：即使随后取天气失败，也不会丢日记
            saved = true
            finalizePendingImages(state.imageUri)
            clearDraft()
            // 双保险：非当日的日记不取天气（天气是写那天的现场快照）
            if (!DateFormatter.isToday(state.diaryDate)) {
                _uiState.update {
                    it.copy(id = newId, saving = false, fetchingWeather = false, dirty = false)
                }
                _events.send(EditEvent.Finished)
                return@launch
            }
            _uiState.update {
                it.copy(id = newId, saving = false, fetchingWeather = true, dirty = false)
            }
            // 定位不可用 → 先用记住的城市，仍没有才弹省市选择
            val fetch = (if (useLocation) weatherRepository.byDeviceLocation() else null)
                ?: weatherRepository.byRememberedCity()
            if (fetch != null) {
                try {
                    diaryRepository.updateWeather(newId, fetch.snapshot, fetch.latitude, fetch.longitude)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 日记已落库，天气补写失败不应让页面卡在"正在获取天气"
                }
                _uiState.update { it.copy(fetchingWeather = false) }
                _events.send(EditEvent.Finished)
            } else {
                // 定位不可用 → 降级为省市选择
                _uiState.update {
                    it.copy(
                        fetchingWeather = false,
                        cityPicker = CityPickerState(provinces = provinceCitySource.provinces())
                    )
                }
            }
        }
    }

    /** 用户确认放弃修改，或页面在没有未保存修改时退出：清理本次新复制的草稿图。 */
    fun onDiscard() {
        val state = _uiState.value
        if (leaving || state.saving || state.fetchingWeather) return
        leaving = true
        viewModelScope.launch {
            pendingLocalImages.toList().forEach { diaryRepository.deleteLocalImage(it) }
            pendingLocalImages.clear()
            clearDraft()
            _events.send(EditEvent.Finished)
        }
    }

    private suspend fun finalizePendingImages(savedImageUri: String?) {
        val toDelete = pendingLocalImages.filter { it != savedImageUri }
        pendingLocalImages.clear()
        toDelete.forEach { diaryRepository.deleteLocalImage(it) }
    }

    private suspend fun cleanupReplacedImage(state: EditUiState) {
        val original = originalImageUri
        if (originalImageSource == ImageSource.LOCAL &&
            original != null &&
            original != state.imageUri
        ) {
            diaryRepository.deleteLocalImage(original)
        }
    }

    private fun updateState(transform: (EditUiState) -> EditUiState) {
        val current = _uiState.value
        if (leaving || current.isInputLocked) return
        val next = transform(current)
        val result = next.copy(dirty = !saved && snapshotOf(next) != initialSnapshot)
        _uiState.value = result
        persistDraft(result)
    }

    // ---------------- 草稿在进程重建后恢复 ----------------

    private fun persistDraft(state: EditUiState) {
        savedStateHandle[KEY_CONTENT] = state.content
        savedStateHandle[KEY_DATE_EPOCH_DAY] = state.diaryDate.toEpochDay()
        savedStateHandle[KEY_IMAGE_URI] = state.imageUri
        savedStateHandle[KEY_IMAGE_SOURCE] = state.imageSource?.name
        savedStateHandle[KEY_PENDING_IMAGES] = ArrayList(pendingLocalImages)
    }

    @Suppress("UNCHECKED_CAST")
    private fun restoreDraft() {
        val pending = savedStateHandle.get<ArrayList<String>>(KEY_PENDING_IMAGES)
        if (pending != null) pendingLocalImages.addAll(pending)

        val hasDraft = savedStateHandle.get<String>(KEY_CONTENT) != null ||
            savedStateHandle.get<Long>(KEY_DATE_EPOCH_DAY) != null ||
            savedStateHandle.get<String>(KEY_IMAGE_URI) != null
        if (!hasDraft) return

        val source = savedStateHandle.get<String>(KEY_IMAGE_SOURCE)
            ?.let { name -> ImageSource.entries.firstOrNull { it.name == name } }
        val draftImageUri = savedStateHandle.get<String>(KEY_IMAGE_URI)?.takeIf { uri ->
            when (source) {
                ImageSource.LOCAL -> diaryRepository.localImageExists(uri)
                ImageSource.REMOTE -> uri.startsWith("http://", true) || uri.startsWith("https://", true)
                null -> false
            }
        }
        val current = _uiState.value
        val restored = current.copy(
            content = savedStateHandle.get<String>(KEY_CONTENT) ?: current.content,
            diaryDate = savedStateHandle.get<Long>(KEY_DATE_EPOCH_DAY)
                ?.let(LocalDate::ofEpochDay) ?: current.diaryDate,
            imageUri = draftImageUri,
            imageSource = if (draftImageUri != null) source else null,
            loading = false
        )
        _uiState.value = restored.copy(dirty = snapshotOf(restored) != initialSnapshot)
    }

    private fun clearDraft() {
        savedStateHandle.remove<String>(KEY_CONTENT)
        savedStateHandle.remove<Long>(KEY_DATE_EPOCH_DAY)
        savedStateHandle.remove<String>(KEY_IMAGE_URI)
        savedStateHandle.remove<String>(KEY_IMAGE_SOURCE)
        savedStateHandle.remove<ArrayList<String>>(KEY_PENDING_IMAGES)
    }

    private data class StateSnapshot(
        val content: String,
        val diaryDate: LocalDate,
        val imageUri: String?
    )

    private fun snapshotOf(state: EditUiState) =
        StateSnapshot(state.content, state.diaryDate, state.imageUri)

    companion object {
        private const val KEY_CONTENT = "draft_content"
        private const val KEY_DATE_EPOCH_DAY = "draft_date_epoch_day"
        private const val KEY_IMAGE_URI = "draft_image_uri"
        private const val KEY_IMAGE_SOURCE = "draft_image_source"
        private const val KEY_PENDING_IMAGES = "draft_pending_local_images"

        fun factory(
            diaryId: Long?,
            diaryRepository: DiaryRepository,
            weatherRepository: WeatherRepository,
            provinceCitySource: ProvinceCitySource
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                EditViewModel(
                    diaryId = diaryId,
                    diaryRepository = diaryRepository,
                    weatherRepository = weatherRepository,
                    provinceCitySource = provinceCitySource,
                    savedStateHandle = createSavedStateHandle()
                )
            }
        }
    }
}
