package com.int16stone;

import net.minecraft.world.item.Item;

/**
 * The Portable Signal Reader: hold it in either hand and look at a hanging wire or at a block with posts; the client
 * (`ReaderHud`) shows the wire's signals, or labels each post with what it is and what it carries.
 */
public class PortableReaderItem extends Item {
    public PortableReaderItem(Properties properties) {
        super(properties);
    }
}
