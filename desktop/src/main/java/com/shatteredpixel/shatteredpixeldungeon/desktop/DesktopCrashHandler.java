/*
 * Pixel Dungeon
 * Copyright (C) 2012-2015 Oleg Dolya
 *
 * Shattered Pixel Dungeon
 * Copyright (C) 2014-2026 Evan Debenham
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 */

package com.shatteredpixel.shatteredpixeldungeon.desktop;

import com.watabou.noosa.Game;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

import java.awt.Desktop;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.URI;
import java.util.Locale;
import javax.swing.JOptionPane;
import javax.swing.UIManager;

public class DesktopCrashHandler implements Thread.UncaughtExceptionHandler {

	private static final String DISCORD_URL =
			"https://discord.com/channels/1376267529445572708/1476801970386767893";

	@Override
	public void uncaughtException(Thread thread, Throwable error) {

		String versionName = DesktopLauncher.class.getPackage().getSpecificationVersion();
		if (versionName == null) {
			versionName = System.getProperty("Specification-Version");
		}
		if (versionName == null) {
			versionName = Game.version != null ? Game.version : "0.0.0";
		}

		int versionCode = Game.versionCode;
		String implVer = DesktopLauncher.class.getPackage().getImplementationVersion();
		if (implVer == null) implVer = System.getProperty("Implementation-Version");
		if (implVer != null) {
			try {
				versionCode = Integer.parseInt(implVer);
			} catch (NumberFormatException ignored) {}
		}

		String title = DesktopLauncher.class.getPackage().getSpecificationTitle();
		if (title == null) {
			title = System.getProperty("Specification-Title");
		}
		if (title == null) {
			title = "Shattered Pixel Dungeon QoL";
		}

		Game.reportException(error);

		StringWriter sw = new StringWriter();
		PrintWriter pw = new PrintWriter(sw);
		error.printStackTrace(pw);
		pw.flush();
		String exceptionMsg = sw.toString();

		//shorten/simplify exception message to make it easier to fit into a message box
		exceptionMsg = exceptionMsg.replaceAll("\\(.*:([0-9]*)\\)", "($1)");
		exceptionMsg = exceptionMsg.replace("com.shatteredpixel.shatteredpixeldungeon.", "");
		exceptionMsg = exceptionMsg.replace("com.watabou.", "");
		exceptionMsg = exceptionMsg.replace("com.badlogic.gdx.", "");
		exceptionMsg = exceptionMsg.replace("\t", "  "); //shortens length of tabs

		//replace ' and " with similar equivalents as tinyfd hates them for some reason
		exceptionMsg = exceptionMsg.replace('\'', '’');
		exceptionMsg = exceptionMsg.replace('"', '”');

		if (exceptionMsg.length() > 1000) {
			exceptionMsg = exceptionMsg.substring(0, 1000) + "...";
		}

		String fullLog = title + " Crash Log\n" +
				"Version: " + versionName + " (" + versionCode + ")\n" +
				"OS: " + System.getProperty("os.name") + " (" + System.getProperty("os.arch") + ")\n\n" +
				sw.toString();

		String crashMsg;
		if (exceptionMsg.contains("Couldn’t create window")) {
			crashMsg = title + " was not able to initialize its graphics display, sorry about that!\n\n" +
					"This usually happens when your graphics card has misconfigured drivers or does not support openGL 2.0+.\n\n" +
					"Please copy the log or take a screenshot and post it in #daltons-mod-spd on Discord:\n" +
					DISCORD_URL + "\n\n" +
					"version: " + versionName + " (" + versionCode + ")\n" +
					exceptionMsg;
		} else {
			crashMsg = title + " has run into an error it cannot recover from and has crashed, sorry about that!\n\n" +
					"Please copy the log or take a screenshot and post it in #daltons-mod-spd on Discord:\n" +
					DISCORD_URL + "\n\n" +
					"version: " + versionName + " (" + versionCode + ")\n" +
					exceptionMsg;
		}

		showCrashDialog(title, crashMsg, fullLog);
		System.exit(1);
	}

	private static void showCrashDialog(String title, String message, String fullLog) {
		final String dialogTitle = title + " Has Crashed!";
		String copyButton = "Copy Log";

		try {
			UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
			while (true) {
				Object[] options = new Object[]{"OK", copyButton, "Discord"};
				int choice = JOptionPane.showOptionDialog(
						null,
						message,
						dialogTitle,
						JOptionPane.DEFAULT_OPTION,
						JOptionPane.ERROR_MESSAGE,
						null,
						options,
						options[0]
				);
				if (choice == 1) { // User clicked Copy Log
					copyToClipboard(fullLog);
					copyButton = "Copied!";
					continue;
				} else if (choice == 2) { // User clicked Discord
					openWebpage(DISCORD_URL);
					continue;
				}
				break;
			}
			return;
		} catch (Throwable ignored) {
			// Fallback to TinyFileDialogs if Swing fails or is unavailable
		}

		boolean openDiscord = TinyFileDialogs.tinyfd_messageBox(
				dialogTitle,
				message + "\n\nOpen #daltons-mod-spd on Discord?",
				"yesno", "error", false
		);
		if (openDiscord) {
			openWebpage(DISCORD_URL);
		}
	}

	private static void copyToClipboard(String text) {
		try {
			StringSelection selection = new StringSelection(text);
			Toolkit.getDefaultToolkit().getSystemClipboard().setContents(selection, selection);
		} catch (Throwable ignored) {}
	}

	private static void openWebpage(String url) {
		try {
			if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
				Desktop.getDesktop().browse(new URI(url));
				return;
			}
		} catch (Throwable ignored) {}

		try {
			String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
			if (os.contains("win")) {
				new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", url).start();
			} else if (os.contains("mac")) {
				new ProcessBuilder("open", url).start();
			} else {
				new ProcessBuilder("xdg-open", url).start();
			}
		} catch (Throwable ignored) {}
	}
}
