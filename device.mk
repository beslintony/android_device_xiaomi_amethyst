# AmethystOS recovery UI v2 (typed AmethystUiController)
$(call soong_config_set_bool,recovery,amethyst_ui_v2,true)
#
# SPDX-FileCopyrightText: The LineageOS Project
# SPDX-License-Identifier: Apache-2.0
#

# Generic ramdisk allow list
$(call inherit-product, $(SRC_TARGET_DIR)/product/generic_ramdisk.mk)

# Project ID Quota
$(call inherit-product, $(SRC_TARGET_DIR)/product/emulated_storage.mk)

# Dalvik vm configs
# Dalvik heap for the 8 GB+ amethyst SKUs (from AxionOS via EvolutionX;
# LineageOS has no 8192 profile in frameworks/native).
$(call inherit-product, device/xiaomi/amethyst/phone-xhdpi-8192-dalvik-heap.mk)

# pKVM
$(call inherit-product, packages/modules/Virtualization/apex/product_packages.mk)

# Qualcomm
$(call inherit-product, hardware/qcom-caf/common/common.mk)

# A/B
$(call inherit-product, $(SRC_TARGET_DIR)/product/virtual_ab_ota/launch_with_vendor_ramdisk.mk)

AB_OTA_POSTINSTALL_CONFIG += \
    RUN_POSTINSTALL_system=true \
    POSTINSTALL_PATH_system=system/bin/otapreopt_script \
    FILESYSTEM_TYPE_system=erofs \
    POSTINSTALL_OPTIONAL_system=true

AB_OTA_POSTINSTALL_CONFIG += \
    RUN_POSTINSTALL_vendor=true \
    POSTINSTALL_PATH_vendor=bin/checkpoint_gc \
    FILESYSTEM_TYPE_vendor=erofs \
    POSTINSTALL_OPTIONAL_vendor=true

PRODUCT_PACKAGES += \
    checkpoint_gc \
    otapreopt_script

# AmethystOS recovery touch-mode helper: replays the touch HAL boot
# sequence in recovery so FocalTech touch reports (see touchmode/).
PRODUCT_PACKAGES += touchmode.recovery

# API
BOARD_SHIPPING_API_LEVEL := 34
PRODUCT_SHIPPING_API_LEVEL := $(BOARD_SHIPPING_API_LEVEL)

# Audio
$(call soong_config_set_bool, android_hardware_audio, skip_speaker_layout_channel_mask_field, true)

PRODUCT_PACKAGES += \
    android.hardware.audio.service

PRODUCT_PACKAGES += \
    android.hardware.audio.effect@7.0-impl \
    android.hardware.audio@7.1-impl \
    android.hardware.soundtrigger@2.3-impl

PRODUCT_PACKAGES += \
    audioadsprpcd \
    audio.bluetooth.default \
    audio.r_submix.default \
    audio.usb.default

PRODUCT_PACKAGES += \
    lib_bt_aptx \
    lib_bt_ble \
    lib_bt_bundle \
    libagm_compress_plugin \
    libagm_mixer_plugin \
    libagm_pcm_plugin \
    libagmclient \
    libaudiochargerlistener \
    libbatterylistener \
    libfmpal \
    libhfp_pal \
    libqcompostprocbundle \
    libqcomvisualizer \
    libqcomvoiceprocessing \
    libsndcardparser \
    libvolumelistener

AUDIO_HAL_DIR := hardware/qcom-caf/sm8650/audio/primary-hal
AUDIO_PAL_DIR := hardware/qcom-caf/sm8650/audio/pal/

PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/configs/audio/audio_policy_configuration.xml:$(TARGET_COPY_OUT_VENDOR)/etc/audio/sku_volcano/audio_policy_configuration.xml \
    $(LOCAL_PATH)/configs/audio/adsp_sleep_monitor.conf:$(TARGET_COPY_OUT_VENDOR)/etc/audio/sku_volcano/adsp_sleep_monitor.conf

PRODUCT_COPY_FILES += \
    $(AUDIO_HAL_DIR)/configs/volcano/microphone_characteristics.xml:$(TARGET_COPY_OUT_VENDOR)/etc/microphone_characteristics.xml \
    $(AUDIO_PAL_DIR)/configs/volcano/card-defs.xml:$(TARGET_COPY_OUT_VENDOR)/etc/card-defs.xml

PRODUCT_COPY_FILES += \
    $(AUDIO_HAL_DIR)/configs/common/codec2/media_codecs_c2_audio.xml:$(TARGET_COPY_OUT_VENDOR)/etc/media_codecs_c2_audio.xml

PRODUCT_COPY_FILES += \
    frameworks/av/services/audiopolicy/config/audio_policy_volumes.xml:$(TARGET_COPY_OUT_VENDOR)/etc/audio_policy_volumes.xml \
    frameworks/av/services/audiopolicy/config/default_volume_tables.xml:$(TARGET_COPY_OUT_VENDOR)/etc/default_volume_tables.xml \
    frameworks/av/services/audiopolicy/config/r_submix_audio_policy_configuration.xml:$(TARGET_COPY_OUT_VENDOR)/etc/r_submix_audio_policy_configuration.xml

PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.hardware.audio.low_latency.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.audio.low_latency.xml \
    frameworks/native/data/etc/android.hardware.audio.pro.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.audio.pro.xml \
    frameworks/native/data/etc/android.software.midi.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.software.midi.xml

# Bluetooth
PRODUCT_PACKAGES += \
    android.hardware.bluetooth.audio-impl

PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.hardware.bluetooth.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.bluetooth.xml \
    frameworks/native/data/etc/android.hardware.bluetooth_le.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.bluetooth_le.xml

# Kernel
PRODUCT_ENABLE_UFFD_GC := true

# Boot control
PRODUCT_PACKAGES += \
    android.hardware.boot-service.qti \
    android.hardware.boot-service.qti.recovery

# Camera
# Override the stock CamX settings: video EIS disabled at 1080p, the
# EIS 2.0 offline IPE node corrupts chroma at that resolution.
PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/configs/camera/camxoverridesettings.txt:$(TARGET_COPY_OUT_ODM)/etc/camera/camxoverridesettings.txt \
    $(LOCAL_PATH)/configs/camera/camxoverridesettings_global.txt:$(TARGET_COPY_OUT_ODM)/etc/camera/camxoverridesettings_global.txt

PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.hardware.camera.flash-autofocus.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.camera.flash-autofocus.xml \
    frameworks/native/data/etc/android.hardware.camera.front.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.camera.front.xml \
    frameworks/native/data/etc/android.hardware.camera.full.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.camera.full.xml \
    frameworks/native/data/etc/android.hardware.camera.raw.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.camera.raw.xml

# Codec2
PRODUCT_PACKAGES += \
    libqti_c2_store_abi_check

# Display
PRODUCT_PACKAGES += \
    android.hardware.graphics.mapper@4.0-impl-qti-display \
    vendor.qti.hardware.display.allocator-service \
    vendor.qti.hardware.display.demura-service

PRODUCT_PACKAGES += \
    android.hardware.graphics.composer3-V2-ndk.vendor \
    vendor.qti.hardware.display.composer3-V1-ndk.vendor \
    vendor.qti.hardware.display.config-V11-ndk.vendor

PRODUCT_PACKAGES += \
    init.qti.display_boot.rc \
    init.qti.display_boot.sh

$(foreach display_id, 4630946480857061762 4630946958764744578 4630947033390710914, \
    $(eval PRODUCT_COPY_FILES += \
        $(LOCAL_PATH)/configs/display/displayconfig.xml:$(TARGET_COPY_OUT_VENDOR)/etc/displayconfig/display_id_$(display_id).xml \
    ))

# DRM
PRODUCT_PACKAGES += \
    android.hardware.drm-service.clearkey

# Euicc
PRODUCT_PACKAGES += \
    XiaomiEuicc

PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.hardware.telephony.euicc.xml:$(TARGET_COPY_OUT_PRODUCT)/etc/permissions/android.hardware.telephony.euicc.xml

# Fingerprint
$(call soong_config_set,XIAOMI_BIOMETRICS_FINGERPRINT,IMPL_VER,V2)
PRODUCT_PACKAGES += \
    android.hardware.biometrics.fingerprint-service.xiaomi \
    libudfpshandler

PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.hardware.fingerprint.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.fingerprint.xml

# Graphics
PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.hardware.vulkan.compute-0.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.vulkan.compute-0.xml \
    frameworks/native/data/etc/android.hardware.vulkan.level-1.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.vulkan.level-1.xml \
    frameworks/native/data/etc/android.hardware.vulkan.version-1_1.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.vulkan.version-1_1.xml \
    frameworks/native/data/etc/android.hardware.vulkan.version-1_3.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.vulkan.version-1_3.xml \
    frameworks/native/data/etc/android.software.vulkan.deqp.level-2023-03-01.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.software.vulkan.deqp.level.xml

PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.hardware.opengles.aep.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.opengles.aep.xml \
    frameworks/native/data/etc/android.software.opengles.deqp.level-2023-03-01.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.software.opengles.deqp.level.xml

# GNSS
PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.hardware.location.gps.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.location.gps.xml

# Hypsy
PRODUCT_PACKAGES += \
    xiaomi.system.hypsys.common-service

# Health
PRODUCT_PACKAGES += \
    android.hardware.health-service.qti \
    android.hardware.health-service.qti_recovery \
    vendor.lineage.health-service.default

$(call soong_config_set_bool,lineage_health,charging_control_supports_bypass,false)

# IPACM
PRODUCT_PACKAGES += \
    ipacm \
    IPACM_cfg.xml \
    IPACM_Filter_cfg.xml

# Init
PRODUCT_PACKAGES += \
    charger_fw_fstab.qti \
    fstab.qcom \
    ueventd-odm.rc \
    ueventd.qcom.rc

PRODUCT_PACKAGES += \
    init.qcom.factory.rc \
    init.qcom.rc \
    init.recovery.qcom.rc \
    init.target.power.rc \
    init.amethystos.rc \
    init.target.rc

# Recovery charger/PD discovery support. ADSP kernel modules are staged in
# vendor_boot through BOARD_VENDOR_RAMDISK_RECOVERY_KERNEL_MODULES_LOAD.
# The recovery variant pulls in libjson and the QMI libraries transitively;
# normal vendor variants are already provided by amethyst-vendor.mk.
PRODUCT_PACKAGES += \
    pd-mapper.recovery

PRODUCT_PACKAGES += \
    init.class_main.sh \
    init.kernel.post_boot-memory.sh \
    init.kernel.post_boot-volcano.sh \
    init.kernel.post_boot-volcano_2_2_1.sh \
    init.kernel.post_boot-volcano_3_2_1.sh \
    init.kernel.post_boot-volcano_default_4_3_1.sh \
    init.kernel.post_boot.sh \
    init.qcom.class_core.sh \
    init.qcom.early_boot.sh \
    init.qcom.post_boot.sh \
    init.qcom.sh

PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/rootdir/etc/fstab.qcom:$(TARGET_COPY_OUT_VENDOR_RAMDISK)/first_stage_ramdisk/fstab.qcom

# IR
PRODUCT_PACKAGES += \
    android.hardware.ir-service.example

PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.hardware.consumerir.xml:$(TARGET_COPY_OUT_ODM)/etc/permissions/android.hardware.consumerir.xml

# Keymint
PRODUCT_PACKAGES += \
    android.hardware.hardware_keystore_V3.xml

PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.software.device_id_attestation.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.software.device_id_attestation.xml \
    frameworks/native/data/etc/android.hardware.keystore.app_attest_key.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.keystore.app_attest_key.xml

# Media
PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/configs/media/media_codecs_performance_volcano_v0.xml:$(TARGET_COPY_OUT_VENDOR)/etc/media_codecs_performance_volcano_v0.xml \
    $(LOCAL_PATH)/configs/media/media_profiles_V1_0.xml:$(TARGET_COPY_OUT_VENDOR)/etc/media_profiles_V1_0.xml \
    $(LOCAL_PATH)/configs/media/media_profiles_volcano_amethyst_v0.xml:$(TARGET_COPY_OUT_VENDOR)/etc/media_profiles_volcano_amethyst_v0.xml \
    $(LOCAL_PATH)/configs/media/video_system_specs.json:$(TARGET_COPY_OUT_VENDOR)/etc/media_volcano_v0/video_system_specs.json

# Memtrack
PRODUCT_PACKAGES += \
    vendor.qti.hardware.memtrack-service

# Network
PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.software.ipsec_tunnels.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.software.ipsec_tunnels.xml

# NFC
PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.hardware.nfc.hce.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.nfc.hce.xml \
    frameworks/native/data/etc/android.hardware.nfc.hcef.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.nfc.hcef.xml \
    frameworks/native/data/etc/android.hardware.nfc.uicc.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.nfc.uicc.xml \
    frameworks/native/data/etc/android.hardware.nfc.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.nfc.xml \
    frameworks/native/data/etc/android.hardware.se.omapi.uicc.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.se.omapi.uicc.xml

# Default permissions for AmethystOS launcher local-file search
PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/configs/default-permissions/default-permissions_com.android.launcher3.xml:$(TARGET_COPY_OUT_PRODUCT)/etc/default-permissions/default-permissions_com.android.launcher3.xml

# Overlay
PRODUCT_PACKAGES += \
    ApertureOverlayAmethyst \
    CarrierConfigOverlayAmethyst \
    FrameworksOverlayAmethyst \
    Launcher3OverlayAmethyst \
    LineageSettingsOverlayAmethyst \
    NfcOverlayAmethyst \
    SecureElementOverlayAmethyst \
    SettingsOverlayAmethyst \
    SettingsProviderOverlayAmethyst \
    SystemUIOverlayAmethyst \
    TelephonyOverlayAmethyst \
    WifiOverlayAmethyst

# Partitions
PRODUCT_USE_DYNAMIC_PARTITIONS := true

PRODUCT_PACKAGES += \
    vendor_bt_firmware_mountpoint \
    vendor_dsp_mountpoint \
    vendor_firmware_mnt_mountpoint

# Power
# Lineage's libperfmgr power HAL replaces the QTI one. Its boosts are data:
# configs/power/powerhint.json decides what each hint writes, instead of the
# heuristics compiled into vendor/qcom/opensource/power.
PRODUCT_PACKAGES += \
    android.hardware.power-service.lineage-libperfmgr

PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/configs/power/powerhint.json:$(TARGET_COPY_OUT_VENDOR)/etc/powerhint.json \
    $(LOCAL_PATH)/configs/power/task_profiles.json:$(TARGET_COPY_OUT_VENDOR)/etc/task_profiles.json

# Double tap to wake stays on the Xiaomi touch node, see power/power-mode.cpp.
$(call soong_config_set,power_libperfmgr,mode_extension_lib,//$(LOCAL_PATH):libpowermode-ext-amethyst)

# libqti-perfd-client is deliberately not built here: the vendor image already
# ships the real QTI client and the perf2 HAL it talks to. Building the stub
# from hardware/qcom-caf/common would collide with that blob.

# Properties
PRODUCT_PACKAGES += \
    amethyst_sku_properties

# QSPA
PRODUCT_PACKAGES += \
    vendor.qti.qspa-service \
    qspa_vendor.rc

# Sensors
PRODUCT_PACKAGES += \
    android.hardware.sensors-service.xiaomi-multihal \
    sensors.dynamic_sensor_hal \
    sensors.xiaomi.v2

PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/configs/sensors/hals.conf:$(TARGET_COPY_OUT_VENDOR)/etc/sensors/hals.conf

PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.hardware.sensor.accelerometer.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.sensor.accelerometer.xml \
    frameworks/native/data/etc/android.hardware.sensor.compass.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.sensor.compass.xml \
    frameworks/native/data/etc/android.hardware.sensor.dynamic.head_tracker.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.sensor.dynamic.head_tracker.xml \
    frameworks/native/data/etc/android.hardware.sensor.gyroscope.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.sensor.gyroscope.xml \
    frameworks/native/data/etc/android.hardware.sensor.light.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.sensor.light.xml \
    frameworks/native/data/etc/android.hardware.sensor.proximity.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.sensor.proximity.xml \
    frameworks/native/data/etc/android.hardware.sensor.stepcounter.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.sensor.stepcounter.xml \
    frameworks/native/data/etc/android.hardware.sensor.stepdetector.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.sensor.stepdetector.xml

# The device uses the prebuilt ST ESE weaver from the vendor blobs.
# Exclude the unused source module, which collides with the odm prebuilt.
PRODUCT_SOURCE_ROOT_DIRS += -vendor/st/opensource/keymaster

# Soong namespaces
PRODUCT_SOONG_NAMESPACES += \
    $(LOCAL_PATH) \
    hardware/google/interfaces \
    hardware/google/pixel/pixelstats \
    hardware/google/pixel/power-libperfmgr \
    hardware/lineage/interfaces/power-libperfmgr \
    hardware/qcom-caf/wlan \
    hardware/qcom-caf/wlan/qcwcn \
    hardware/xiaomi

# Telephony
PRODUCT_PACKAGES += \
    extphonelib \
    extphonelib-product \
    extphonelib.xml \
    extphonelib_product.xml \
    ims-ext-common \
    ims_ext_common.xml \
    qti-telephony-hidl-wrapper \
    qti-telephony-hidl-wrapper-prd \
    qti_telephony_hidl_wrapper.xml \
    qti_telephony_hidl_wrapper_prd.xml \
    qti-telephony-utils \
    qti-telephony-utils-prd \
    qti_telephony_utils.xml \
    qti_telephony_utils_prd.xml \
    telephony-ext

PRODUCT_PACKAGES += \
    qcrilNrDb_vendor

PRODUCT_PACKAGES += \
    xiaomi-telephony-stub

PRODUCT_BOOT_JARS += \
    telephony-ext \
    xiaomi-telephony-stub

PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.hardware.telephony.cdma.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.telephony.cdma.xml \
    frameworks/native/data/etc/android.hardware.telephony.gsm.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.telephony.gsm.xml \
    frameworks/native/data/etc/android.hardware.telephony.ims.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.telephony.ims.xml \
    frameworks/native/data/etc/android.hardware.telephony.mbms.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.telephony.mbms.xml

# Thermal
PRODUCT_PACKAGES += \
    android.hardware.thermal-service.qti

# Touchscreen
PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.hardware.touchscreen.multitouch.jazzhand.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.touchscreen.multitouch.jazzhand.xml

# Update engine
PRODUCT_PACKAGES += \
    update_engine \
    update_engine_sideload \
    update_verifier

# USB
PRODUCT_PACKAGES += \
    android.hardware.usb-service.qti \
    android.hardware.usb.gadget-service.qti \

PRODUCT_PACKAGES += \
    init.qcom.usb.rc \
    init.qcom.usb.sh \
    usb_compositions.conf

PRODUCT_SOONG_NAMESPACES += \
    vendor/qcom/opensource/usb/etc

PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.hardware.usb.accessory.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.usb.accessory.xml \
    frameworks/native/data/etc/android.hardware.usb.host.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.usb.host.xml

# Vendor service manager
PRODUCT_PACKAGES += \
    vndservicemanager

# Verified boot
PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.software.verified_boot.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.software.verified_boot.xml

# Vibrator
PRODUCT_PACKAGES += \
    vibratorfeature-wrapper

# WiFi
PRODUCT_PACKAGES += \
    android.hardware.wifi-service \
    hostapd \
    hostapd_cli \
    libwifi-hal-qcom \
    wpa_cli \
    wpa_supplicant \
    wpa_supplicant.conf

PRODUCT_PACKAGES += \
    firmware_wlanmdsp.otaupdate_symlink \
    firmware_wlan_mac.bin_symlink \
    firmware_WCNSS_qcom_cfg.ini_symlink

PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/configs/wifi/p2p_supplicant_overlay.conf:$(TARGET_COPY_OUT_VENDOR)/etc/wifi/p2p_supplicant_overlay.conf \
    $(LOCAL_PATH)/configs/wifi/vendor_cmd.xml:$(TARGET_COPY_OUT_VENDOR)/etc/wifi/vendor_cmd.xml \
    $(LOCAL_PATH)/configs/wifi/WCNSS_qcom_cfg.ini:$(TARGET_COPY_OUT_VENDOR)/etc/wifi/qca6750/WCNSS_qcom_cfg.ini \
    $(LOCAL_PATH)/configs/wifi/wpa_supplicant_overlay.conf:$(TARGET_COPY_OUT_VENDOR)/etc/wifi/wpa_supplicant_overlay.conf

PRODUCT_COPY_FILES += \
    frameworks/native/data/etc/android.hardware.wifi.direct.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.wifi.direct.xml \
    frameworks/native/data/etc/android.hardware.wifi.passpoint.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.wifi.passpoint.xml \
    frameworks/native/data/etc/android.hardware.wifi.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.wifi.xml \
    frameworks/native/data/etc/android.hardware.wifi.aware.xml:$(TARGET_COPY_OUT_VENDOR)/etc/permissions/android.hardware.wifi.aware.xml

# Inherit the proprietary files
$(call inherit-product, vendor/xiaomi/amethyst/amethyst-vendor.mk)

# Camera GraphicBuffer ABI v34 compat
PRODUCT_PACKAGES += \
    libui-v34

# Audio effects & Media codecs (Dolby Atmos variant when hardware/dolby is present)
ifneq ($(wildcard hardware/dolby/dolby.mk),)
PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/configs/audio/audio_effects_dolby.xml:$(TARGET_COPY_OUT_VENDOR)/etc/audio/sku_volcano/audio_effects.xml \
    $(LOCAL_PATH)/configs/media/media_codecs_volcano_v0_dolby.xml:$(TARGET_COPY_OUT_VENDOR)/etc/media_codecs_volcano_v0.xml
else
PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/configs/audio/audio_effects.xml:$(TARGET_COPY_OUT_VENDOR)/etc/audio/sku_volcano/audio_effects.xml \
    $(LOCAL_PATH)/configs/media/media_codecs_volcano_v0.xml:$(TARGET_COPY_OUT_VENDOR)/etc/media_codecs_volcano_v0.xml
endif

# Optional Dolby Atmos (Daxandere/android_hardware_dolby, forked from crdroidandroid / Lunaris AOSP)
$(call inherit-product-if-exists, hardware/dolby/dolby.mk)


# Optional ViPER4AndroidFX
$(call inherit-product-if-exists, packages/apps/ViPER4AndroidFX/config.mk)

# Recovery ADSP / PD-mapper mountpoint
PRODUCT_COPY_FILES += \
    $(LOCAL_PATH)/rootdir/etc/firmware_mnt.keep:$(TARGET_COPY_OUT_RECOVERY)/root/vendor/firmware_mnt/.keep

# Touch drivers + firmware in the recovery ramdisk. Recovery must stay
# self-contained on every A/B slot: the touch modules were previously
# only staged into vendor_boot, so booting recovery on slot A (whose
# vendor_boot lacked them) failed at /dev/xiaomi-touch and fell back to
# keys-only. Keeping the modules directly in ramdisk-recovery makes touch
# work regardless of the slot's vendor_boot contents.
PRODUCT_COPY_FILES += \
    device/xiaomi/amethyst-kernel/modules/vendor_dlkm/xiaomi_touch.ko:$(TARGET_COPY_OUT_RECOVERY)/root/lib/modules/xiaomi_touch.ko \
    device/xiaomi/amethyst-kernel/modules/vendor_dlkm/focaltech_touch.ko:$(TARGET_COPY_OUT_RECOVERY)/root/lib/modules/focaltech_touch.ko

# Touch firmware in the recovery ramdisk (/vendor/firmware is a ueventd
# firmware search path). The drivers bind during first-stage module
# loading, before /odm is mounted, so ODM-resident firmware is
# unavailable at probe time and touch stays dead (keys-only recovery).
PRODUCT_COPY_FILES += \
    vendor/xiaomi/amethyst/proprietary/odm/firmware/focaltech_ts_fw_tianma_00.bin:$(TARGET_COPY_OUT_RECOVERY)/root/vendor/firmware/focaltech_ts_fw_tianma_00.bin \
    vendor/xiaomi/amethyst/proprietary/odm/firmware/focaltech_ts_fw_tianma_01.bin:$(TARGET_COPY_OUT_RECOVERY)/root/vendor/firmware/focaltech_ts_fw_tianma_01.bin \
    vendor/xiaomi/amethyst/proprietary/odm/firmware/goodix_firmware_csot.bin:$(TARGET_COPY_OUT_RECOVERY)/root/vendor/firmware/goodix_firmware_csot.bin \
    vendor/xiaomi/amethyst/proprietary/odm/firmware/goodix_sec_firmware_csot.bin:$(TARGET_COPY_OUT_RECOVERY)/root/vendor/firmware/goodix_sec_firmware_csot.bin \
    vendor/xiaomi/amethyst/proprietary/odm/firmware/goodix_cfg_group_csot.bin:$(TARGET_COPY_OUT_RECOVERY)/root/vendor/firmware/goodix_cfg_group_csot.bin \
    vendor/xiaomi/amethyst/proprietary/odm/firmware/goodix_cfg_group_csot_SelfDis.bin:$(TARGET_COPY_OUT_RECOVERY)/root/vendor/firmware/goodix_cfg_group_csot_SelfDis.bin \
    vendor/xiaomi/amethyst/proprietary/odm/firmware/goodix_sec_cfg_group_csot.bin:$(TARGET_COPY_OUT_RECOVERY)/root/vendor/firmware/goodix_sec_cfg_group_csot.bin \
    vendor/xiaomi/amethyst/proprietary/odm/firmware/o16u_goodix_thp_config_00.ini:$(TARGET_COPY_OUT_RECOVERY)/root/vendor/firmware/o16u_goodix_thp_config_00.ini \
    vendor/xiaomi/amethyst/proprietary/odm/firmware/o16u_goodix_thp_config_00_vendor.ini:$(TARGET_COPY_OUT_RECOVERY)/root/vendor/firmware/o16u_goodix_thp_config_00_vendor.ini \
    vendor/xiaomi/amethyst/proprietary/odm/firmware/o16u_goodix_thp_config_01.ini:$(TARGET_COPY_OUT_RECOVERY)/root/vendor/firmware/o16u_goodix_thp_config_01.ini \
    vendor/xiaomi/amethyst/proprietary/odm/firmware/o16u_goodix_thp_config_01_vendor.ini:$(TARGET_COPY_OUT_RECOVERY)/root/vendor/firmware/o16u_goodix_thp_config_01_vendor.ini \
    vendor/xiaomi/amethyst/proprietary/odm/firmware/o16u_fts_thp_config_00.ini:$(TARGET_COPY_OUT_RECOVERY)/root/vendor/firmware/o16u_fts_thp_config_00.ini \
    vendor/xiaomi/amethyst/proprietary/odm/firmware/o16u_fts_thp_config_01.ini:$(TARGET_COPY_OUT_RECOVERY)/root/vendor/firmware/o16u_fts_thp_config_01.ini

# Built-in MindTheGapps (cinnamonbun / Android 17) + Google core Material You apps
$(call inherit-product-if-exists, vendor/gapps/arm64/arm64-vendor.mk)
$(call inherit-product-if-exists, vendor/amethyst-google-apps/amethyst-google-apps.mk)

# Pre-compile core UI apps with speed filter to eliminate post-boot JIT jank
PRODUCT_DEXPREOPT_SPEED_APPS += \
    Aperture \
    Settings \
    SystemUI \
    Launcher3QuickStep

# AmethystOS Settings extension, wallpapers, branding overlays & native UVC webcam
PRODUCT_PACKAGES += \
    AmethystParts \
    AmethystWallpapers \
    DeviceAsWebcam \
    LineagePartsOverlayAmethyst \
    LineagePlatformOverlayAmethyst \
    LineageSettingsProviderOverlayAmethyst \
    SetupWizardOverlayAmethyst \
    TelecommOverlayAmethyst \
    UpdaterOverlayAmethyst
