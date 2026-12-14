plugins {
    id("com.android.application") version "9.5.3" apply false
    // AGP 9のビルトインKotlinが使うKotlinのバージョンを指定するためにクラスパスへ追加する
    id("org.jetbrains.kotlin.android") version "2.5.0" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
}
