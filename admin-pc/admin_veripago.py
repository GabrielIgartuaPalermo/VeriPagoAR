import json
import os
import threading
import time
from datetime import datetime
import tkinter as tk
from tkinter import messagebox
import requests

FIREBASE_API_KEY = "AIzaSyALzp4wrCvJl6-ckbE-R5ZQDldaXGXrJ1k"
DATABASE_URL = "https://veripagoar-app-default-rtdb.firebaseio.com"
ADMIN_EMAIL = "igartuapalermo@gmail.com"
SESSION_FILE = os.path.join(os.path.expanduser("~"), ".veripago_admin_session.json")


class VeriPagoAdminApp:
    def __init__(self, root: tk.Tk):
        self.root = root
        self.root.title("VeriPagoAR - Gestor de Cuentas (Admin PC)")
        self.root.geometry("760x560")
        self.root.minsize(680, 480)
        self.root.configure(bg="#090d16")

        self.id_token = None
        self.refresh_token = None
        self.email = None
        self.usuarios = {}
        self.filtro_actual = "todos"
        self.polling_activo = False

        if self.cargar_sesion_guardada():
            self.mostrar_panel_principal()
        else:
            self.mostrar_login()

    def cargar_sesion_guardada(self) -> bool:
        if not os.path.exists(SESSION_FILE):
            return False
        try:
            with open(SESSION_FILE, "r", encoding="utf-8") as f:
                data = json.load(f)
            if data.get("email", "").lower() != ADMIN_EMAIL:
                return False
            self.refresh_token = data.get("refresh_token")
            self.email = data.get("email")
            return self.renovar_token()
        except Exception:
            return False

    def guardar_sesion(self):
        try:
            with open(SESSION_FILE, "w", encoding="utf-8") as f:
                json.dump(
                    {
                        "email": self.email,
                        "refresh_token": self.refresh_token,
                        "guardado_en": int(time.time()),
                    },
                    f,
                )
        except Exception as e:
            print("No se pudo guardar sesión:", e)

    def renovar_token(self) -> bool:
        if not self.refresh_token:
            return False
        try:
            url = f"https://securetoken.googleapis.com/v1/token?key={FIREBASE_API_KEY}"
            resp = requests.post(
                url,
                data={"grant_type": "refresh_token", "refresh_token": self.refresh_token},
                timeout=10,
            )
            if resp.status_code == 200:
                res = resp.json()
                self.id_token = res["id_token"]
                self.refresh_token = res["refresh_token"]
                self.guardar_sesion()
                return True
        except Exception:
            pass
        return False

    def cerrar_sesion(self):
        self.polling_activo = False
        self.id_token = None
        self.refresh_token = None
        self.email = None
        if os.path.exists(SESSION_FILE):
            try:
                os.remove(SESSION_FILE)
            except Exception:
                pass
        self.mostrar_login()

    def limpiar_ventana(self):
        for widget in self.root.winfo_children():
            widget.destroy()

    def mostrar_login(self):
        self.limpiar_ventana()

        card = tk.Frame(self.root, bg="#0f172a", bd=1, relief="solid", highlightbackground="#1e293b", highlightthickness=1)
        card.place(relx=0.5, rely=0.5, anchor="center", width=380, height=340)

        tk.Label(card, text="VeriPagoAR", font=("Segoe UI", 20, "bold"), bg="#0f172a", fg="#ffffff").pack(pady=(26, 2))
        tk.Label(card, text="Panel de Escritorio • Administrador", font=("Segoe UI", 9), bg="#0f172a", fg="#10b981").pack(pady=(0, 18))

        tk.Label(card, text="Correo Administrador:", font=("Segoe UI", 9, "bold"), bg="#0f172a", fg="#94a3b8", anchor="w").pack(fill="x", padx=28)
        self.entry_email = tk.Entry(card, font=("Segoe UI", 10), bg="#020617", fg="#ffffff", insertbackground="#ffffff", relief="flat", highlightthickness=1, highlightbackground="#334155")
        self.entry_email.insert(0, ADMIN_EMAIL)
        self.entry_email.pack(fill="x", padx=28, pady=(4, 12), ipady=6)

        tk.Label(card, text="Contraseña:", font=("Segoe UI", 9, "bold"), bg="#0f172a", fg="#94a3b8", anchor="w").pack(fill="x", padx=28)
        self.entry_pass = tk.Entry(card, show="*", font=("Segoe UI", 10), bg="#020617", fg="#ffffff", insertbackground="#ffffff", relief="flat", highlightthickness=1, highlightbackground="#334155")
        self.entry_pass.pack(fill="x", padx=28, pady=(4, 18), ipady=6)
        self.entry_pass.bind("<Return>", lambda e: self.ejecutar_login())

        self.btn_login = tk.Button(
            card,
            text="Ingresar y Recordar Sesión",
            font=("Segoe UI", 10, "bold"),
            bg="#10b981",
            fg="#020617",
            activebackground="#059669",
            relief="flat",
            cursor="hand2",
            command=self.ejecutar_login,
        )
        self.btn_login.pack(fill="x", padx=28, ipady=8)

        tk.Label(card, text="Tus credenciales quedarán guardadas en esta PC.", font=("Segoe UI", 8), bg="#0f172a", fg="#64748b").pack(pady=(12, 0))

    def ejecutar_login(self):
        email = self.entry_email.get().strip().lower()
        password = self.entry_pass.get()

        if email != ADMIN_EMAIL:
            messagebox.showerror("Acceso denegado", f"Solo el administrador ({ADMIN_EMAIL}) puede usar esta aplicación.")
            return
        if not password:
            messagebox.showwarning("Faltan datos", "Ingresá tu contraseña.")
            return

        self.btn_login.config(state="disabled", text="Conectando...")
        self.root.update()

        try:
            url = f"https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key={FIREBASE_API_KEY}"
            resp = requests.post(
                url,
                json={"email": email, "password": password, "returnSecureToken": True},
                timeout=10,
            )
            data = resp.json()
            if resp.status_code == 200:
                self.id_token = data["idToken"]
                self.refresh_token = data["refreshToken"]
                self.email = email
                self.guardar_sesion()
                self.mostrar_panel_principal()
            else:
                err_msg = data.get("error", {}).get("message", "Error desconocido")
                if "INVALID_LOGIN_CREDENTIALS" in err_msg or "INVALID_PASSWORD" in err_msg:
                    messagebox.showerror("Error", "Contraseña incorrecta o cuenta aún no creada.")
                else:
                    messagebox.showerror("Error de autenticación", err_msg)
        except Exception as e:
            messagebox.showerror("Sin conexión", f"No se pudo conectar con Firebase:\n{e}")
        finally:
            if hasattr(self, "btn_login") and self.btn_login.winfo_exists():
                self.btn_login.config(state="normal", text="Ingresar y Recordar Sesión")

    def mostrar_panel_principal(self):
        self.limpiar_ventana()

        topbar = tk.Frame(self.root, bg="#0f172a", height=58)
        topbar.pack(fill="x", side="top")
        topbar.pack_propagate(False)

        tk.Label(topbar, text="VeriPagoAR", font=("Segoe UI", 14, "bold"), bg="#0f172a", fg="#ffffff").pack(side="left", padx=(18, 6))
        tk.Label(topbar, text="Gestor de Altas y Bajas", font=("Segoe UI", 10), bg="#0f172a", fg="#10b981").pack(side="left")

        btn_salir = tk.Button(
            topbar,
            text="Cerrar Sesión",
            font=("Segoe UI", 9, "bold"),
            bg="#4c0519",
            fg="#fda4af",
            activebackground="#881337",
            relief="flat",
            cursor="hand2",
            command=self.cerrar_sesion,
        )
        btn_salir.pack(side="right", padx=18, ipady=4, ipadx=10)

        tk.Label(topbar, text=self.email, font=("Segoe UI", 9), bg="#0f172a", fg="#94a3b8").pack(side="right", padx=10)

        toolbar = tk.Frame(self.root, bg="#090d16")
        toolbar.pack(fill="x", padx=18, pady=(14, 8))

        self.search_var = tk.StringVar()
        self.search_var.trace_add("write", lambda *args: self.renderizar_lista())

        entry_buscar = tk.Entry(
            toolbar,
            textvariable=self.search_var,
            font=("Segoe UI", 10),
            bg="#0f172a",
            fg="#ffffff",
            insertbackground="#ffffff",
            relief="flat",
            highlightthickness=1,
            highlightbackground="#334155",
        )
        entry_buscar.pack(side="left", fill="x", expand=True, ipady=5, padx=(0, 10))

        for texto, clave in [("Todos", "todos"), ("Sin Verificar", "pendiente"), ("Verificados", "verificada"), ("Dados de Baja", "no_verificada")]:
            b = tk.Button(
                toolbar,
                text=texto,
                font=("Segoe UI", 8, "bold"),
                bg="#1e293b",
                fg="#e2e8f0",
                relief="flat",
                cursor="hand2",
                command=lambda c=clave: self.cambiar_filtro(c),
            )
            b.pack(side="left", padx=2, ipady=5, ipadx=8)

        btn_refresh = tk.Button(
            toolbar,
            text="🔄 Actualizar",
            font=("Segoe UI", 8, "bold"),
            bg="#064e3b",
            fg="#6ee7b7",
            relief="flat",
            cursor="hand2",
            command=self.cargar_usuarios_async,
        )
        btn_refresh.pack(side="right", padx=(8, 0), ipady=5, ipadx=8)

        cont_scroll = tk.Frame(self.root, bg="#090d16")
        cont_scroll.pack(fill="both", expand=True, padx=18, pady=(4, 16))

        self.canvas = tk.Canvas(cont_scroll, bg="#090d16", highlightthickness=0)
        scrollbar = tk.Scrollbar(cont_scroll, orient="vertical", command=self.canvas.yview)
        self.scrollable_frame = tk.Frame(self.canvas, bg="#090d16")

        self.scrollable_frame.bind(
            "<Configure>",
            lambda e: self.canvas.configure(scrollregion=self.canvas.bbox("all")),
        )

        self.canvas_window = self.canvas.create_window((0, 0), window=self.scrollable_frame, anchor="nw")
        self.canvas.bind("<Configure>", lambda e: self.canvas.itemconfig(self.canvas_window, width=e.width))
        self.canvas.configure(yscrollcommand=scrollbar.set)

        self.canvas.pack(side="left", fill="both", expand=True)
        scrollbar.pack(side="right", fill="y")

        self.polling_activo = True
        self.cargar_usuarios_async()
        self.programar_polling()

    def cambiar_filtro(self, clave):
        self.filtro_actual = clave
        self.renderizar_lista()

    def programar_polling(self):
        if not self.polling_activo:
            return
        self.root.after(8000, self._ciclo_polling)

    def _ciclo_polling(self):
        if not self.polling_activo:
            return
        self.cargar_usuarios_async()
        self.programar_polling()

    def cargar_usuarios_async(self):
        threading.Thread(target=self._fetch_usuarios, daemon=True).start()

    def _fetch_usuarios(self):
        try:
            url = f"{DATABASE_URL}/usuarios_autorizados.json?auth={self.id_token}"
            resp = requests.get(url, timeout=10)
            if resp.status_code == 401:
                if self.renovar_token():
                    url = f"{DATABASE_URL}/usuarios_autorizados.json?auth={self.id_token}"
                    resp = requests.get(url, timeout=10)
                else:
                    self.root.after(0, self.cerrar_sesion)
                    return

            if resp.status_code == 200:
                data = resp.json() or {}
                self.usuarios = data
                self.root.after(0, self.renderizar_lista)
        except Exception as e:
            print("Error leyendo usuarios:", e)

    def renderizar_lista(self):
        if not hasattr(self, "scrollable_frame") or not self.scrollable_frame.winfo_exists():
            return

        for w in self.scrollable_frame.winfo_children():
            w.destroy()

        busqueda = self.search_var.get().strip().lower()
        lista = list(self.usuarios.values())
        lista.sort(key=lambda x: x.get("fechaRegistro", 0), reverse=True)

        filtrados = []
        for u in lista:
            email = (u.get("email") or "").lower()
            if email == ADMIN_EMAIL:
                continue
            nombre = (u.get("nombre") or "").lower()
            estado = u.get("estado", "pendiente")

            if busqueda and (busqueda not in email and busqueda not in nombre):
                continue
            if self.filtro_actual == "pendiente" and estado != "pendiente":
                continue
            if self.filtro_actual == "verificada" and estado not in ("verificada", "autorizada"):
                continue
            if self.filtro_actual == "no_verificada" and estado not in ("no_verificada", "no_autorizada"):
                continue

            filtrados.append(u)

        if not filtrados:
            tk.Label(
                self.scrollable_frame,
                text="No hay cuentas de usuarios en esta vista.",
                font=("Segoe UI", 10),
                bg="#090d16",
                fg="#64748b",
            ).pack(pady=40)
            return

        for u in filtrados:
            self.crear_tarjeta_usuario(u)

    def crear_tarjeta_usuario(self, u: dict):
        uid = u.get("uid", "")
        nombre = u.get("nombre") or "Sin nombre"
        email = u.get("email") or uid
        estado = u.get("estado", "pendiente")
        ts = u.get("fechaRegistro", 0)
        fecha_str = datetime.fromtimestamp(ts / 1000).strftime("%d/%m/%Y %H:%M") if ts else "Fecha desconocida"

        if estado in ("verificada", "autorizada"):
            badge_txt = "VERIFICADA (ALTA)"
            badge_bg = "#064e3b"
            badge_fg = "#34d399"
        elif estado in ("no_verificada", "no_autorizada"):
            badge_txt = "DADA DE BAJA (BLOQUEADA)"
            badge_bg = "#4c0519"
            badge_fg = "#fb7185"
        else:
            badge_txt = "SIN VERIFICAR"
            badge_bg = "#451a03"
            badge_fg = "#fbbf24"

        card = tk.Frame(self.scrollable_frame, bg="#0f172a", highlightbackground="#1e293b", highlightthickness=1)
        card.pack(fill="x", pady=5, ipady=8)

        left = tk.Frame(card, bg="#0f172a")
        left.pack(side="left", fill="both", expand=True, padx=14)

        top_row = tk.Frame(left, bg="#0f172a")
        top_row.pack(fill="x")

        tk.Label(top_row, text=nombre, font=("Segoe UI", 11, "bold"), bg="#0f172a", fg="#ffffff").pack(side="left")
        tk.Label(top_row, text=f"  {badge_txt}  ", font=("Segoe UI", 8, "bold"), bg=badge_bg, fg=badge_fg).pack(side="left", padx=10)

        tk.Label(left, text=f"{email}   •   Registrado: {fecha_str}", font=("Segoe UI", 9), bg="#0f172a", fg="#94a3b8", anchor="w").pack(fill="x", pady=(3, 0))

        right = tk.Frame(card, bg="#0f172a")
        right.pack(side="right", padx=14)

        tk.Button(
            right,
            text="✅ Dar de Alta",
            font=("Segoe UI", 9, "bold"),
            bg="#10b981",
            fg="#020617",
            activebackground="#059669",
            relief="flat",
            cursor="hand2",
            command=lambda id_u=uid, em=email: self.cambiar_estado(id_u, em, "verificada"),
        ).pack(side="left", padx=4, ipady=5, ipadx=10)

        tk.Button(
            right,
            text="🚫 Dar de Baja",
            font=("Segoe UI", 9, "bold"),
            bg="#e11d48",
            fg="#ffffff",
            activebackground="#be123c",
            relief="flat",
            cursor="hand2",
            command=lambda id_u=uid, em=email: self.cambiar_estado(id_u, em, "no_verificada"),
        ).pack(side="left", padx=4, ipady=5, ipadx=10)

    def cambiar_estado(self, uid: str, email: str, nuevo_estado: str):
        accion_txt = "DAR DE ALTA (Verificar)" if nuevo_estado == "verificada" else "DAR DE BAJA (Bloquear permanentemente)"
        if not messagebox.askyesno("Confirmar acción", f"¿Seguro que querés {accion_txt} la cuenta:\n\n{email}?"):
            return

        def _patch():
            try:
                url = f"{DATABASE_URL}/usuarios_autorizados/{uid}.json?auth={self.id_token}"
                payload = {
                    "estado": nuevo_estado,
                    "fechaRespuesta": int(time.time() * 1000),
                    "respondidoPor": self.email,
                }
                resp = requests.patch(url, json=payload, timeout=10)
                if resp.status_code == 401 and self.renovar_token():
                    url = f"{DATABASE_URL}/usuarios_autorizados/{uid}.json?auth={self.id_token}"
                    resp = requests.patch(url, json=payload, timeout=10)

                if resp.status_code == 200:
                    self._fetch_usuarios()
                else:
                    self.root.after(0, lambda: messagebox.showerror("Error", f"Firebase rechazó el cambio ({resp.status_code})."))
            except Exception as e:
                self.root.after(0, lambda: messagebox.showerror("Error de red", str(e)))

        threading.Thread(target=_patch, daemon=True).start()


if __name__ == "__main__":
    root = tk.Tk()
    app = VeriPagoAdminApp(root)
    root.mainloop()
