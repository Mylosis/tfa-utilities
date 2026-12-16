package com.tfautilities.mvp;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import net.runelite.client.util.Filepath;

final class BoardFiles
{
	private BoardFiles()
	{
	}

	static void write(Filepath pluginDirectory, long profileId, long millis, String json) throws IOException
	{
		Filepath folder = pluginDirectory.join("mvp", Long.toUnsignedString(profileId));
		folder.createDirectories();
		Filepath destination = folder.joinSegment(millis + "-" + UUID.randomUUID() + ".json");
		Filepath temporary = folder.createTempFile("board-", ".tmp");
		try
		{
			temporary.write(json);
			try
			{
				temporary.moveTo(destination, StandardCopyOption.ATOMIC_MOVE);
			}
			catch (AtomicMoveNotSupportedException unsupported)
			{
				temporary.moveTo(destination);
			}
		}
		finally
		{
			temporary.deleteIfExists();
		}
	}
}
