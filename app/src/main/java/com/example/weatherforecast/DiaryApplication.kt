package com.example.weatherforecast

import android.app.Application
import com.example.weatherforecast.data.local.CityMemory
import com.example.weatherforecast.data.local.DiaryDatabase
import com.example.weatherforecast.data.local.ImageStore
import com.example.weatherforecast.data.local.ProvinceCitySource
import com.example.weatherforecast.data.location.LocationProvider
import com.example.weatherforecast.data.remote.QWeatherApi
import com.example.weatherforecast.data.repository.DiaryRepository
import com.example.weatherforecast.data.repository.WeatherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 手动依赖注入容器：进程级单例的装配点。
 * 只做"创建并持有"，不写任何业务逻辑。
 */
class DiaryApplication : Application() {

    /** 只用于应用级兜底任务，生命周期与进程一致。 */
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    //SupervisorJob 一个子协程失败不影响其他子协程进行
    /*Dispatchers   .Main-主线程，更新UI
                    .Default 密集型计算，排序解析JSON
                    .IO 文件，网络，数据库
     该进程适合后台任务
     */


    //by lazy 懒加载 第一次用到的时候才创造 且只创造一次
    val database: DiaryDatabase by lazy { DiaryDatabase.build(this) }

    val imageStore: ImageStore by lazy { ImageStore(this) }

    val diaryRepository: DiaryRepository by lazy {
        DiaryRepository(database.diaryDao(), imageStore)
    }

    val locationProvider: LocationProvider by lazy { LocationProvider(this) }

    val provinceCitySource: ProvinceCitySource by lazy { ProvinceCitySource(this) }

    val cityMemory: CityMemory by lazy { CityMemory(this) }

    val weatherRepository: WeatherRepository by lazy {
        WeatherRepository(
            weatherService = QWeatherApi.create(BuildConfig.QWEATHER_HOST),
            locationProvider = locationProvider,
            cityMemory = cityMemory,
            apiKey = BuildConfig.QWEATHER_KEY
        )
    }

    override fun onCreate() {
        super.onCreate()
        //在协程内启动一个挂起函数，清理未被引用但存在于文件目录内的图片
        //runCatching相当于简化版try/catch
        //此处写法为静默处理，即只处理，失败也不抛异常不报错
        applicationScope.launch {
            runCatching { diaryRepository.cleanupOrphanImages() }
        }
    }
}
