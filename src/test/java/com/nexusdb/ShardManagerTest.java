package com.nexusdb;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ShardManagerTest {

    @Test
    void shouldAssignKeyToValidShard() {

        ShardManager manager = new ShardManager(3);

        int shardId = manager.getShardId("student");

        assertTrue(shardId >= 0);
        assertTrue(shardId < 3);
    }

    @Test
    void shouldReturnSameShardForSameKey() {

        ShardManager manager = new ShardManager(3);

        int first = manager.getShardId("student");
        int second = manager.getShardId("student");

        assertEquals(first, second);
    }

    @Test
    void shouldRejectEmptyKey() {

        ShardManager manager = new ShardManager(3);

        assertThrows(
                IllegalArgumentException.class,
                () -> manager.getShardId("")
        );
    }

    @Test
    void shouldRejectZeroShards() {

        assertThrows(
                IllegalArgumentException.class,
                () -> new ShardManager(0)
        );
    }
}
