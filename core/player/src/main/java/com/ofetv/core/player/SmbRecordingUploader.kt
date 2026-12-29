package com.ofetv.core.player

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import com.ofetv.core.data.preferences.SmbConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.util.EnumSet
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Uploads completed DVR recordings to a user-configured SMB2/SMB3 network share (NAS / PC).
 */
@Singleton
class SmbRecordingUploader @Inject constructor() {

    suspend fun testConnection(config: SmbConfig): Boolean = withContext(Dispatchers.IO) {
        if (!config.isConfigured()) return@withContext false
        SMBClient().use { client ->
            client.connect(config.host).use { connection ->
                val auth = buildAuth(config)
                connection.authenticate(auth).use { session ->
                    (session.connectShare(config.shareName) as? DiskShare)?.use { share ->
                        share.isConnected
                    } ?: false
                }
            }
        }
    }

    suspend fun uploadFile(localFile: File, config: SmbConfig): String = withContext(Dispatchers.IO) {
        require(config.isConfigured()) { "SMB host and share name are required" }
        require(localFile.exists()) { "Recording file does not exist: ${localFile.absolutePath}" }

        SMBClient().use { client ->
            client.connect(config.host).use { connection ->
                connection.authenticate(buildAuth(config)).use { session ->
                    val share = session.connectShare(config.shareName) as DiskShare
                    share.use { diskShare ->
                        val folder = config.folderPath.trim('/', '\\')
                        if (folder.isNotEmpty() && !diskShare.folderExists(folder)) {
                            diskShare.mkdir(folder)
                        }
                        val remotePath = if (folder.isEmpty()) {
                            localFile.name
                        } else {
                            "$folder\\${localFile.name}"
                        }

                        diskShare.openFile(
                            remotePath,
                            EnumSet.of(AccessMask.GENERIC_WRITE),
                            null,
                            SMB2ShareAccess.ALL,
                            SMB2CreateDisposition.FILE_OVERWRITE_IF,
                            null,
                        ).use { remoteFile ->
                            remoteFile.outputStream.use { out ->
                                FileInputStream(localFile).use { input ->
                                    input.copyTo(out, bufferSize = 64 * 1024)
                                }
                            }
                        }
                        "smb://${config.host}/${config.shareName}/$remotePath"
                    }
                }
            }
        }
    }

    private fun buildAuth(config: SmbConfig): AuthenticationContext =
        if (config.username.isBlank()) {
            AuthenticationContext.guest()
        } else {
            AuthenticationContext(config.username, config.password.toCharArray(), "")
        }
}
