package com.sensescan.guidance.wording.english

import com.sensescan.guidance.wording.GuideKeys
import com.sensescan.guidance.wording.NoticeKeys
import com.sensescan.guidance.wording.PhraseKey

/** The live guidance and the camera notices, in English. */
internal val guidanceTexts: Map<PhraseKey, String> = mapOf(
    GuideKeys.codeFound to "Code found",
    GuideKeys.holdStill to "Hold still",
    GuideKeys.scanned to "Scanned",
    GuideKeys.codeLost to "Code lost",
    GuideKeys.codeUnreadable to "Still cannot read it. If there is no code here, try another part of the product; if there is, move back a little or change the angle.",
    GuideKeys.tooClose to "Move back a little",
    GuideKeys.voiceSample to "This is how the guidance voice sounds.",
    GuideKeys.directionLeft to "Left",
    GuideKeys.directionRight to "Right",
    GuideKeys.directionUp to "Up",
    GuideKeys.directionDown to "Down",
    GuideKeys.directionCloser to "Closer",
    GuideKeys.movePhoneLeft to "Move the phone left",
    GuideKeys.movePhoneRight to "Move the phone right",
    GuideKeys.movePhoneUp to "Move the phone up",
    GuideKeys.movePhoneDown to "Move the phone down",
    GuideKeys.movePhoneCloser to "Move the phone closer",
    GuideKeys.vibrationOff to "Vibration is turned off in the phone's settings.",
    GuideKeys.torchOn to "Flashlight on",
    NoticeKeys.firstTime to "Move the phone slowly; the sounds guide you to the code.",
    NoticeKeys.noCodeYet to "No code found yet. Move the phone slowly or turn the product.",
    NoticeKeys.zoomIn to "Zooming in, hold the phone still",
    NoticeKeys.zoomOut to "Zooming out",
    NoticeKeys.zoomNormal to "Normal view",
    NoticeKeys.torchBattery to "Battery low: %1\$d%%",
    NoticeKeys.cameraPermissionRationale to "SenseScan needs camera access to find and read codes.",
    NoticeKeys.cameraPermissionDenied to "Camera permission was denied. Open this app's system settings and allow the camera to use live guidance.",
    NoticeKeys.volumeLow to "The volume is low.",
    NoticeKeys.volumeZero to "The volume is at zero: turn it up to hear the guidance.",
    NoticeKeys.channelRefusal to "Tones, vibration and voice guidance cannot all be off. You would have no guidance.",
    NoticeKeys.noCamera to "This device has no back camera. You can read codes from an image.",
)
