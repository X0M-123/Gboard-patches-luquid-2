group = "app.morphe"

patches {
    about {
        name = "Gboard Liquid Glass Patches"
        description = "Liquid Glass translucent theme patch for Gboard"
        source = "git@github.com:X0M-123/Gboard-patches-luquid-2.git"
        author = "X0M-123"
        contact = "noreply@github.com"
        website = "https://github.com/X0M-123/Gboard-patches-luquid-2"
        license = "GNU General Public License v3.0"
    }
}

dependencies {
    implementation(project(":extensions:liquid-glass"))
}
