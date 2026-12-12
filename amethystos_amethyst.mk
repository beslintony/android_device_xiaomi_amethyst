#
# SPDX-FileCopyrightText: The LineageOS Project
# SPDX-License-Identifier: Apache-2.0
#
# AmethystOS product for the Redmi Note 14 Pro+ 5G (amethyst).
# Inherits the hardware-tuned LineageOS product and only changes identity,
# release properties, and the OTA endpoint.
#

$(call inherit-product, device/xiaomi/amethyst/lineage_amethyst.mk)

PRODUCT_NAME := amethystos_amethyst
PRODUCT_DEVICE := amethyst
PRODUCT_MANUFACTURER := Xiaomi
PRODUCT_BRAND := AmethystOS
PRODUCT_MODEL := Redmi Note 14 Pro+ 5G

# AmethystOS identity and OTA endpoint.
# version must stay in sync with the release tag and ota/amethyst.json.
PRODUCT_PRODUCT_PROPERTIES += \
    ro.amethystos.version=0.2.0 \
    ro.amethystos.channel=UNOFFICIAL \
    lineage.updater.uri=https://beslintony.github.io/amethystos/ota/amethyst.json

# Calm Amethyst boot animation
TARGET_BOOTANIMATION := device/xiaomi/amethyst/branding/bootanimation.zip

# Build a user build that reports release keys when the signing keys are present.
# The key directory itself lives outside the source tree (see docs/SIGNING.md).
