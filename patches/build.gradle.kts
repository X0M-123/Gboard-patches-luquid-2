plugins {
    alias(libs.plugins.morphe.patches)
}

patches {
    about {
        name = "Gboard Liquid Glass Patches"
        description = "Custom Morphe patch adding translucent Liquid Glass background, blur, luminous border, and glass ripple to Gboard while keeping letters crisp."
        source = "https://github.com/YOUR_USERNAME/gboard-liquid-glass-morphe"
        author = "Custom Patch"
        contact = "https://github.com/YOUR_USERNAME/gboard-liquid-glass-morphe"
        website = "https://github.com/YOUR_USERNAME/gboard-liquid-glass-morphe"
        license = "GNU General Public License v3.0"
    }
}

dependencies {
    implementation(project(":extensions:liquid-glass"))
}
