package com.example.multiagent.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCallControlManagerTest {

  @Test
  fun parseOutboundBanglaCallWithElenaWake() {
    val req = VoiceCallControlManager.parseCallCommand("Elena, আম্মুকে কল দাও")
    assertNotNull(req)
    assertEquals(CallIntentType.OUTBOUND_DIAL, req?.type)
    assertEquals("আম্মু", req?.rawTarget)
  }

  @Test
  fun parseOutboundEnglishCallWithEthanAndSpeaker() {
    val req = VoiceCallControlManager.parseCallCommand("Ethan, Call Rahim on speaker")
    assertNotNull(req)
    assertEquals(CallIntentType.OUTBOUND_DIAL, req?.type)
    assertTrue(req?.rawTarget?.contains("Rahim") == true)
    assertTrue(req?.useSpeaker == true)
  }

  @Test
  fun parseWhatsAppCallCommand() {
    val req = VoiceCallControlManager.parseCallCommand("হোয়াটসঅ্যাপে রাহিমকে কল দাও")
    assertNotNull(req)
    assertEquals(CallIntentType.WHATSAPP_CALL, req?.type)
    assertEquals("রাহিম", req?.rawTarget)
  }

  @Test
  fun parseIncomingAnswerAndRejectCommands() {
    assertEquals(
      CallIntentType.INCOMING_ANSWER,
      VoiceCallControlManager.parseCallCommand("রিসিভ করো")?.type,
    )
    assertEquals(
      CallIntentType.INCOMING_ANSWER,
      VoiceCallControlManager.parseCallCommand("Answer")?.type,
    )
    assertEquals(
      CallIntentType.INCOMING_REJECT,
      VoiceCallControlManager.parseCallCommand("কেটে দাও")?.type,
    )
    assertEquals(
      CallIntentType.INCOMING_REJECT,
      VoiceCallControlManager.parseCallCommand("Reject")?.type,
    )
  }

  @Test
  fun nonCallSentenceReturnsNull() {
    assertNull(VoiceCallControlManager.parseCallCommand("আজকের আবহাওয়া কেমন?"))
    assertNull(VoiceCallControlManager.parseCallCommand("ইউটিউব খোলো"))
  }
}
