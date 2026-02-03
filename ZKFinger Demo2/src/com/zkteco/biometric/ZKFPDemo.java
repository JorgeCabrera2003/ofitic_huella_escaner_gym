package com.zkteco.biometric;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.OutputStream;

public class ZKFPDemo extends JFrame {
	// Componentes de la interfaz
	private JButton btnOpen;
	private JButton btnClose;
	private JButton btnEnroll;
	private JButton btnVerify;
	private JButton btnIdentify;
	private JButton btnCheckPerson;
	private JLabel lblStatus;
	private JLabel lblPersonInfo;
	private JTextField txtCedula;
	private JTextArea textArea;
	private JLabel lblFingerprintImage;

	// Variables para el manejo de huellas
	private int fpWidth = 0;
	private int fpHeight = 0;
	private byte[] lastRegTemp = new byte[2048];
	private int cbRegTemp = 0;
	private byte[][] regtemparray = new byte[3][2048];
	private boolean bRegister = false;
	private boolean bIdentify = true;
	private int iFid = 1;
	private int enroll_idx = 0;
	private byte[] imgbuf = null;
	private byte[] template = new byte[2048];
	private int[] templateLen = new int[1];
	private boolean mbStop = true;
	private long mhDevice = 0;
	private long mhDB = 0;
	private WorkThread workThread = null;

	// Variables para la persona actual
	private String currentPersonCedula = "";
	private String currentPersonName = "";
	private String currentPersonLastName = "";

	// Configuración de la base de datos
	private static final String DB_URL = "jdbc:mysql://172.16.4.20:3306/ofitic_gym";
	private static final String DB_USER = "root";
	private static final String DB_PASSWORD = "dbroot";

	// Configuración de la API Laravel
	private static final String API_URL = "http://172.16.4.20/api/check-fingerprint";

	public ZKFPDemo() {
		initializeUI();
		setupEventHandlers();
        setIconImage();
		// Abrir dispositivo automáticamente al iniciar
		SwingUtilities.invokeLater(this::openDevice);
	}

    private void setIconImage() {
        try {
            ImageIcon icon = new ImageIcon(getClass().getResource("/icono.png"));
            this.setIconImage(icon.getImage());
        } catch (Exception e) {
            System.err.println("No se pudo cargar el icono: " + e.getMessage());
        }
    }

	private void initializeUI() {
		this.setLayout(null);
		this.setTitle("Sistema de Huellas Digitales");
		this.setSize(600, 700);
		this.setLocationRelativeTo(null);
		this.setResizable(false);

		// Cargar y mostrar el logo
		try {
			ImageIcon logoIcon = new ImageIcon(getClass().getResource("/logo.png"));
			// Redimensionar si es necesario
			Image image = logoIcon.getImage().getScaledInstance(250, 150, Image.SCALE_SMOOTH);
			logoIcon = new ImageIcon(image);

			JLabel logoLabel = new JLabel(logoIcon);
			logoLabel.setBounds(300, -62, 300, 250); // Posición a la derecha de los botones
			this.add(logoLabel);
		} catch (Exception e) {
			System.err.println("No se pudo cargar el logo: " + e.getMessage());
		}

		// Botones y controles
		btnOpen = new JButton("Abrir Dispositivo");
		btnOpen.setBounds(20, 20, 150, 30);
		this.add(btnOpen);

		btnClose = new JButton("Cerrar Dispositivo");
		btnClose.setBounds(180, 20, 150, 30);
		this.add(btnClose);

		btnCheckPerson = new JButton("Verificar Persona");
		btnCheckPerson.setBounds(20, 70, 150, 30);
		this.add(btnCheckPerson);

		txtCedula = new JTextField();
		txtCedula.setBounds(180, 70, 150, 30);
		this.add(txtCedula);

		lblPersonInfo = new JLabel("Ingrese una cédula y presione Verificar");
		lblPersonInfo.setBounds(20, 110, 400, 30);
		this.add(lblPersonInfo);

		btnEnroll = new JButton("Registrar Huella");
		btnEnroll.setBounds(20, 150, 150, 30);
		btnEnroll.setEnabled(false);
		this.add(btnEnroll);

		btnVerify = new JButton("Verificar Huella");
		btnVerify.setBounds(180, 150, 150, 30);
		btnVerify.setEnabled(false);
		this.add(btnVerify);

		btnIdentify = new JButton("Identificar Huella");
		btnIdentify.setBounds(340, 150, 150, 30);
		btnIdentify.setEnabled(false);
		this.add(btnIdentify);

		lblStatus = new JLabel("Estado: Dispositivo no conectado");
		lblStatus.setBounds(20, 190, 400, 30);
		this.add(lblStatus);

		lblFingerprintImage = new JLabel();
		lblFingerprintImage.setBounds(150, 230, 256, 300);
		lblFingerprintImage.setBorder(BorderFactory.createLineBorder(Color.BLACK));
		this.add(lblFingerprintImage);

		textArea = new JTextArea();
		JScrollPane scrollPane = new JScrollPane(textArea);
		scrollPane.setBounds(20, 540, 550, 100);
		this.add(scrollPane);

		this.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
	}

	private void setupEventHandlers() {
		btnOpen.addActionListener(e -> openDevice());
		btnClose.addActionListener(e -> closeDevice());
		btnCheckPerson.addActionListener(e -> checkPerson());
		btnEnroll.addActionListener(e -> startEnrollment());
		btnVerify.addActionListener(e -> startVerification());
		btnIdentify.addActionListener(e -> startIdentification());

		this.addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent e) {
				closeDevice();
			}
		});
	}

	private void openDevice() {
		if (mhDevice != 0) {
			showMessage("El dispositivo ya está abierto");
			return;
		}

		int ret = FingerprintSensorEx.Init();
		if (ret != FingerprintSensorErrorCode.ZKFP_ERR_OK) {
			showMessage("Error al inicializar: " + getErrorDescription(ret));
			return;
		}

		ret = FingerprintSensorEx.GetDeviceCount();
		if (ret <= 0) {
			showMessage("No se detectaron dispositivos conectados");
			FingerprintSensorEx.Terminate();
			return;
		}

		mhDevice = FingerprintSensorEx.OpenDevice(0);
		if (mhDevice == 0) {
			showMessage("Error al abrir el dispositivo");
			FingerprintSensorEx.Terminate();
			return;
		}

		mhDB = FingerprintSensorEx.DBInit();
		if (mhDB == 0) {
			showMessage("Error al inicializar la base de datos de huellas");
			FingerprintSensorEx.CloseDevice(mhDevice);
			FingerprintSensorEx.Terminate();
			mhDevice = 0;
			return;
		}

		// Configurar parámetros del dispositivo
		byte[] paramValue = new byte[4];
		int[] size = new int[1];
		size[0] = 4;

		FingerprintSensorEx.GetParameters(mhDevice, 1, paramValue, size);
		fpWidth = byteArrayToInt(paramValue);

		size[0] = 4;
		FingerprintSensorEx.GetParameters(mhDevice, 2, paramValue, size);
		fpHeight = byteArrayToInt(paramValue);

		imgbuf = new byte[fpWidth * fpHeight];
		mbStop = false;
		workThread = new WorkThread();
		workThread.start();

		// Cargar todas las huellas de la base de datos al iniciar
		loadAllFingerprintsFromDatabase();

		btnOpen.setEnabled(false);
		btnClose.setEnabled(true);
		btnCheckPerson.setEnabled(true);
		btnIdentify.setEnabled(true);
		lblStatus.setText("Estado: Dispositivo conectado");
		showMessage("Dispositivo inicializado correctamente");
		showMessage("Modo identificación activado - Coloque su dedo en el sensor");
	}

	private void loadAllFingerprintsFromDatabase() {
		try {
			Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
			String sql = "SELECT fid, fingerprint FROM fingerprints";
			PreparedStatement stmt = conn.prepareStatement(sql);
			ResultSet rs = stmt.executeQuery();

			while (rs.next()) {
				byte[] fingerprint = rs.getBytes("fingerprint");
				int fid = rs.getInt("fid");
				FingerprintSensorEx.DBAdd(mhDB, fid, fingerprint);
				if (fid >= iFid) {
					iFid = fid + 1;
				}
			}

			rs.close();
			stmt.close();
			conn.close();
			showMessage("Huellas cargadas desde la base de datos: " + (iFid - 1));
		} catch (SQLException ex) {
			showMessage("Error al cargar huellas de la base de datos: " + ex.getMessage());
			ex.printStackTrace();
		}
	}

	private void closeDevice() {
		mbStop = true;

		if (workThread != null) {
			try {
				workThread.join(1000);
			} catch (InterruptedException e) {
				e.printStackTrace();
			}
			workThread = null;
		}

		if (mhDB != 0) {
			FingerprintSensorEx.DBFree(mhDB);
			mhDB = 0;
		}

		if (mhDevice != 0) {
			FingerprintSensorEx.CloseDevice(mhDevice);
			mhDevice = 0;
		}

		FingerprintSensorEx.Terminate();

		btnOpen.setEnabled(true);
		btnClose.setEnabled(false);
		btnCheckPerson.setEnabled(false);
		btnEnroll.setEnabled(false);
		btnVerify.setEnabled(false);
		btnIdentify.setEnabled(false);
		lblStatus.setText("Estado: Dispositivo no conectado");
		showMessage("Dispositivo cerrado correctamente");
	}

	private void checkPerson() {
		String cedula = txtCedula.getText().trim();
		if (cedula.isEmpty()) {
			showMessage("Por favor ingrese una cédula");
			return;
		}

		try {
			Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
			String sql = "SELECT nombre, apellido FROM personals WHERE cedula = ?";
			PreparedStatement stmt = conn.prepareStatement(sql);
			stmt.setString(1, cedula);
			ResultSet rs = stmt.executeQuery();

			if (rs.next()) {
				currentPersonCedula = cedula;
				currentPersonName = rs.getString("nombre");
				currentPersonLastName = rs.getString("apellido");

				lblPersonInfo.setText("Persona: " + currentPersonName + " " + currentPersonLastName);

				// Verificar si ya tiene huella registrada
				if (checkFingerprintExists(cedula)) {
					showMessage("Esta persona ya tiene una huella registrada");
					btnEnroll.setEnabled(false);
					btnVerify.setEnabled(true);
					btnIdentify.setEnabled(true);
				} else {
					showMessage("Persona encontrada. Puede registrar una nueva huella");
					btnEnroll.setEnabled(true);
					btnVerify.setEnabled(false);
					btnIdentify.setEnabled(true);
				}
			} else {
				lblPersonInfo.setText("Persona no encontrada");
				showMessage("No se encontró una persona con esa cédula");
				btnEnroll.setEnabled(false);
				btnVerify.setEnabled(false);
				btnIdentify.setEnabled(true);
			}

			rs.close();
			stmt.close();
			conn.close();
		} catch (SQLException ex) {
			showMessage("Error al consultar la base de datos: " + ex.getMessage());
			ex.printStackTrace();
		}
	}

	private boolean checkFingerprintExists(String cedula) {
		try {
			Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
			String sql = "SELECT id FROM fingerprints WHERE case_id = ?";
			PreparedStatement stmt = conn.prepareStatement(sql);
			stmt.setString(1, cedula);
			ResultSet rs = stmt.executeQuery();

			boolean exists = rs.next();

			rs.close();
			stmt.close();
			conn.close();

			return exists;
		} catch (SQLException ex) {
			showMessage("Error al verificar huella: " + ex.getMessage());
			return false;
		}
	}

	private void startEnrollment() {
		if (currentPersonCedula.isEmpty()) {
			showMessage("Primero verifique una persona");
			return;
		}

		enroll_idx = 0;
		bRegister = true;
		bIdentify = false;
		showMessage("Por favor coloque el dedo 3 veces para el registro");
	}

	private void startVerification() {
		if (currentPersonCedula.isEmpty()) {
			showMessage("Primero verifique una persona");
			return;
		}

		bRegister = false;
		bIdentify = false;
		showMessage("Coloque el dedo para verificación");
	}

	private void startIdentification() {
		bRegister = false;
		bIdentify = true;
		showMessage("Coloque el dedo para identificación");
	}

	private void saveFingerprintToDatabase(byte[] template, int length) {
		try {
			Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);

			// Primero verificamos si ya existe un registro para esta cédula
			String checkSql = "SELECT id FROM fingerprints WHERE case_id = ?";
			PreparedStatement checkStmt = conn.prepareStatement(checkSql);
			checkStmt.setString(1, currentPersonCedula);
			ResultSet rs = checkStmt.executeQuery();

			if (rs.next()) {
				// Actualizar registro existente
				String updateSql = "UPDATE fingerprints SET fingerprint = ?, fid = ? WHERE case_id = ?";
				PreparedStatement updateStmt = conn.prepareStatement(updateSql);
				updateStmt.setBytes(1, template);
				updateStmt.setInt(2, iFid);
				updateStmt.setString(3, currentPersonCedula);
				updateStmt.executeUpdate();
				updateStmt.close();
				showMessage("Huella actualizada correctamente");
			} else {
				// Insertar nuevo registro
				String insertSql = "INSERT INTO fingerprints (fingerprint, fid, case_id) VALUES (?, ?, ?)";
				PreparedStatement insertStmt = conn.prepareStatement(insertSql);
				insertStmt.setBytes(1, template);
				insertStmt.setInt(2, iFid);
				insertStmt.setString(3, currentPersonCedula);
				insertStmt.executeUpdate();
				insertStmt.close();
				showMessage("Huella registrada correctamente");
			}

			rs.close();
			checkStmt.close();
			conn.close();

			// También agregamos la huella a la base de datos en memoria
			FingerprintSensorEx.DBAdd(mhDB, iFid, template);
			iFid++;

		} catch (SQLException ex) {
			showMessage("Error al guardar la huella: " + ex.getMessage());
			ex.printStackTrace();
		}
	}

	private void sendFingerprintMatchToAPI(int fid) {
		new Thread(() -> {
			try {
				Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
				String sql = "SELECT case_id FROM fingerprints WHERE fid = ?";
				PreparedStatement stmt = conn.prepareStatement(sql);
				stmt.setInt(1, fid);
				ResultSet rs = stmt.executeQuery();

				if (rs.next()) {
					String cedula = rs.getString("case_id");

					// Configurar la conexión HTTP
					URL url = new URL(API_URL);
					HttpURLConnection connection = (HttpURLConnection) url.openConnection();
					connection.setRequestMethod("POST");
					connection.setRequestProperty("Content-Type", "application/json");
					connection.setRequestProperty("Accept", "application/json");
					connection.setDoOutput(true);

					// Crear el JSON con la cédula
					String jsonInputString = "{\"cedula\": \"" + cedula + "\", \"tipo\": \"HUELLA\"}";

					try(OutputStream os = connection.getOutputStream()) {
						byte[] input = jsonInputString.getBytes("utf-8");
						os.write(input, 0, input.length);
					}

					int responseCode = connection.getResponseCode();
					if (responseCode == HttpURLConnection.HTTP_OK) {
						showMessage("Asistencia registrada correctamente via API");
					} else {
						showMessage("Error al registrar asistencia. Código: " + responseCode);
					}

					connection.disconnect();
				}

				rs.close();
				stmt.close();
				conn.close();
			} catch (Exception ex) {
				showMessage("Error al comunicarse con la API: " + ex.getMessage());
				ex.printStackTrace();
			}
		}).start();
	}

	private void showMessage(String message) {
		SwingUtilities.invokeLater(() -> {
			textArea.append(message + "\n");
			textArea.setCaretPosition(textArea.getDocument().getLength());
		});
	}

	private String getErrorDescription(int errorCode) {
		switch (errorCode) {
			case -1: return "Inicialización fallida";
			case -2: return "Error de conexión";
			case -3: return "No hay dispositivos conectados";
			case -4: return "Interfaz no soportada";
			case -5: return "Parámetro inválido";
			case -6: return "Error al abrir dispositivo";
			case -7: return "Manejador inválido";
			case -8: return "Error al capturar imagen";
			case -9: return "Error al extraer plantilla";
			case -10: return "Operación suspendida";
			case -11: return "Memoria insuficiente";
			case -12: return "Ya se está capturando una huella";
			case -13: return "Error al agregar plantilla a memoria";
			case -14: return "Error al agregar plantilla";
			case -17: return "Operación fallida";
			case -18: return "Captura cancelada";
			case -20: return "Comparación fallida";
			case -22: return "Error al combinar plantillas";
			case -24: return "Error al procesar imagen";
			default: return "Error desconocido (" + errorCode + ")";
		}
	}

	public static byte[] intToByteArray(int number) {
		byte[] abyte = new byte[4];
		abyte[0] = (byte) (0xff & number);
		abyte[1] = (byte) ((0xff00 & number) >> 8);
		abyte[2] = (byte) ((0xff0000 & number) >> 16);
		abyte[3] = (byte) ((0xff000000 & number) >> 24);
		return abyte;
	}

	public static int byteArrayToInt(byte[] bytes) {
		int number = bytes[0] & 0xFF;
		number |= ((bytes[1] << 8) & 0xFF00);
		number |= ((bytes[2] << 16) & 0xFF0000);
		number |= ((bytes[3] << 24) & 0xFF000000);
		return number;
	}

	private class WorkThread extends Thread {
		@Override
		public void run() {
			while (!mbStop) {
				templateLen[0] = 2048;
				int ret = FingerprintSensorEx.AcquireFingerprint(mhDevice, imgbuf, template, templateLen);

				if (ret == FingerprintSensorErrorCode.ZKFP_ERR_OK) {
					// Verificación de dedo falso
					byte[] paramValue = new byte[4];
					int[] size = new int[1];
					size[0] = 4;
					int nFakeStatus = 0;

					ret = FingerprintSensorEx.GetParameters(mhDevice, 2004, paramValue, size);
					nFakeStatus = byteArrayToInt(paramValue);

					if (ret == 0 && (byte)(nFakeStatus & 31) != 31) {
						showMessage("Advertencia: Posible dedo falso detectado");
						continue;
					}

					// Mostrar imagen de la huella
					showFingerprintImage(imgbuf);

					// Procesar la huella según el modo actual
					processFingerprint(template, templateLen[0]);
				}

				try {
					Thread.sleep(100);
				} catch (InterruptedException e) {
					e.printStackTrace();
				}
			}
		}
	}

	private void showFingerprintImage(byte[] imgBuf) {
		int width = fpWidth;
		int height = fpHeight;
		int[] pixels = new int[width * height];

		for (int i = 0; i < pixels.length; i++) {
			int gray = imgBuf[i] & 0xFF;
			pixels[i] = new Color(gray, gray, gray).getRGB();
		}

		ImageIcon icon = new ImageIcon(createImageFromPixels(pixels, width, height));
		SwingUtilities.invokeLater(() -> {
			lblFingerprintImage.setIcon(icon);
			lblFingerprintImage.setText("");
		});
	}

	private Image createImageFromPixels(int[] pixels, int width, int height) {
		return Toolkit.getDefaultToolkit().createImage(
				new java.awt.image.MemoryImageSource(width, height, pixels, 0, width));
	}

	private void processFingerprint(byte[] template, int length) {
		if (bRegister) {
			processEnrollment(template, length);
		} else if (bIdentify) {
			processIdentification(template);
		} else {
			processVerification(template);
		}
	}

	private void processEnrollment(byte[] template, int length) {
		int[] fid = new int[1];
		int[] score = new int[1];
		int ret = FingerprintSensorEx.DBIdentify(mhDB, template, fid, score);

		if (ret == 0) {
			showMessage("Esta huella ya está registrada (ID: " + fid[0] + ")");
			bRegister = false;
			enroll_idx = 0;
			return;
		}

		if (enroll_idx > 0 && FingerprintSensorEx.DBMatch(mhDB, regtemparray[enroll_idx-1], template) <= 0) {
			showMessage("Por favor coloque el mismo dedo las 3 veces");
			return;
		}

		System.arraycopy(template, 0, regtemparray[enroll_idx], 0, 2048);
		enroll_idx++;

		if (enroll_idx == 3) {
			int[] _retLen = new int[1];
			_retLen[0] = 2048;
			byte[] regTemp = new byte[_retLen[0]];

			ret = FingerprintSensorEx.DBMerge(mhDB, regtemparray[0], regtemparray[1], regtemparray[2], regTemp, _retLen);

			if (ret == 0) {
				ret = FingerprintSensorEx.DBAdd(mhDB, iFid, regTemp);

				if (ret == 0) {
					saveFingerprintToDatabase(regTemp, _retLen[0]);
					cbRegTemp = _retLen[0];
					System.arraycopy(regTemp, 0, lastRegTemp, 0, cbRegTemp);
					showMessage("Registro exitoso para: " + currentPersonName + " " + currentPersonLastName);
					iFid++;

					// Volver al modo identificación después de registrar
					bIdentify = true;
					showMessage("Modo identificación activado - Coloque su dedo en el sensor");
				} else {
					showMessage("Error al agregar huella: " + getErrorDescription(ret));
				}
			} else {
				showMessage("Error al combinar huellas: " + getErrorDescription(ret));
			}

			bRegister = false;
			enroll_idx = 0;
		} else {
			showMessage("Coloque el dedo " + (3 - enroll_idx) + " veces más");
		}
	}

	private void processVerification(byte[] template) {
		if (cbRegTemp <= 0) {
			showMessage("Primero registre una huella");
			return;
		}

		int ret = FingerprintSensorEx.DBMatch(mhDB, lastRegTemp, template);

		if (ret > 0) {
			showMessage("Verificación exitosa. Puntaje: " + ret + "\nPersona: " + currentPersonName + " " + currentPersonLastName);
		} else {
			showMessage("Verificación fallida. Error: " + getErrorDescription(ret));
		}
	}

	private void processIdentification(byte[] template) {
		int[] fid = new int[1];
		int[] score = new int[1];
		int ret = FingerprintSensorEx.DBIdentify(mhDB, template, fid, score);

		if (ret == 0) {
			// Buscar la informacion de la persona asociada a esta huella
			String personInfo = getPersonInfoByFingerprintId(fid[0]);
			showMessage("Identificación exitosa. ID: " + fid[0] + ", Puntaje: " + score[0] + "\n" + personInfo);

			// Enviar la cédula a la API Laravel
			sendFingerprintMatchToAPI(fid[0]);
		} else {
			showMessage("Identificación fallida. Error: " + getErrorDescription(ret));
		}
	}

	private String getPersonInfoByFingerprintId(int fid) {
		try {
			Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
			String sql = "SELECT p.nombre, p.apellido FROM fingerprints f " +
					"JOIN personals p ON f.case_id = p.cedula " +
					"WHERE f.fid = ?";
			PreparedStatement stmt = conn.prepareStatement(sql);
			stmt.setInt(1, fid);
			ResultSet rs = stmt.executeQuery();

			if (rs.next()) {
				return "Persona: " + rs.getString("nombre") + " " + rs.getString("apellido");
			}

			rs.close();
			stmt.close();
			conn.close();
		} catch (SQLException ex) {
			ex.printStackTrace();
		}

		return "Información no disponible";
	}

	public static void main(String[] args) {
		// Verificar que el driver de MySQL esté disponible
		try {
			Class.forName("com.mysql.cj.jdbc.Driver");
		} catch (ClassNotFoundException e) {
			JOptionPane.showMessageDialog(null, "Error: No se encontró el driver de MySQL", "Error", JOptionPane.ERROR_MESSAGE);
			return;
		}

		SwingUtilities.invokeLater(() -> {
			ZKFPDemo system = new ZKFPDemo();
			system.setVisible(true);
		});
	}
}