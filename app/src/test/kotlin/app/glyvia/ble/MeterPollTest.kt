package app.glyvia.ble

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MeterPollTest {
  @Test
  fun keepsPollingWhileLinkStaysConnected() = runBlocking {
    val closed = CompletableDeferred<Throwable?>()
    val live = object : MeterLiveConnection {
      override suspend fun awaitDisconnected(): Throwable? = closed.await()
      override fun close() {
        closed.complete(null)
      }
    }

    assertFalse(disconnectedWithin(live, 20))
  }

  @Test
  fun stopsPollingWhenLinkDisconnects() = runBlocking {
    val closed = CompletableDeferred<Throwable?>()
    val live = object : MeterLiveConnection {
      override suspend fun awaitDisconnected(): Throwable? = closed.await()
      override fun close() {
        closed.complete(null)
      }
    }
    closed.complete(MeterSyncException("Meter disconnected"))

    assertTrue(disconnectedWithin(live, 20))
  }
}
