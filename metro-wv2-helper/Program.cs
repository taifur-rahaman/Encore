using System;
using System.Collections.Generic;
using System.IO;
using System.Linq;
using System.Text.Json;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;
using Timer = System.Windows.Forms.Timer;

namespace MetroWv2Helper
{
    static class Program
    {
        private static string? _outputPath;
        private static string _provider = "youtube";
        private static string? _loginUrl;
        private static string? _profile;
        private static bool _renew;

        [STAThread]
        static void Main(string[] args)
        {
            // Parse arguments
            for (int i = 0; i < args.Length; i++)
            {
                if (args[i] == "--output" && i + 1 < args.Length)
                {
                    _outputPath = args[i + 1];
                }
                else if (args[i] == "--login-url" && i + 1 < args.Length)
                {
                    var uri = new Uri(args[i + 1]);
                    if (uri.Scheme != "https" || (uri.Host != "music.youtube.com" && uri.Host != "www.youtube.com" && uri.Host != "accounts.google.com"))
                        throw new ArgumentException("Unsupported login URL");
                    _loginUrl = uri.AbsoluteUri;
                }
                else if (args[i] == "--profile" && i + 1 < args.Length)
                {
                    _profile = Path.GetFullPath(args[i + 1]);
                }
                else if (args[i] == "--renew")
                {
                    _renew = true;
                }
                else if (args[i] == "--provider" && i + 1 < args.Length)
                {
                    _provider = args[i + 1].ToLowerInvariant();
                }
            }

            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);
            Application.Run(new LoginForm(_outputPath, _provider, _loginUrl, _provider == "youtube" ? _profile : null, _renew));
        }
    }

    public class LoginForm : Form
    {
        private WebView2 _webView;
        private readonly string? _outputPath;
        private string _provider;
        private readonly string? _loginUrl;
        private readonly LoginCompletion _completion = new();
        private readonly Timer _extractionTimer = new() { Interval = 500 };
        private bool _extracting;
        private string? _userDataFolder;
        // The signed-in browser profile Encore keeps, so the sign-in can be renewed later without the user.
        private readonly string? _profile;
        private readonly bool _renew;
        private readonly DateTime _started = DateTime.UtcNow;
        private DateTime? _signedInSince;

        // Metrolist reads this exit code to point the user to Token login.
        private const int WebView2UnavailableExitCode = 3;

        public LoginForm(string? outputPath, string provider, string? loginUrl, string? profile = null, bool renew = false)
        {
            _profile = profile;
            _renew = renew && profile != null;
            _outputPath = outputPath;
            _provider = provider;
            _loginUrl = loginUrl;
            Text = provider == "spotify" ? "Encore sign-in for Spotify" : "Encore sign-in for YouTube Music";
            Size = new System.Drawing.Size(800, 800);
            StartPosition = FormStartPosition.CenterScreen;

            if (_renew)
            {
                ShowInTaskbar = false;
                FormBorderStyle = FormBorderStyle.None;
                Opacity = 0;
                StartPosition = FormStartPosition.Manual;
                Location = new System.Drawing.Point(-32000, -32000);
            }

            _webView = new WebView2 { Dock = DockStyle.Fill };
            Controls.Add(_webView);

            InitializeAsync();
        }

        // Renewing must never take the keyboard from a game or another app.
        protected override bool ShowWithoutActivation => _renew;
        protected override CreateParams CreateParams
        {
            get
            {
                var parameters = base.CreateParams;
                if (_renew) parameters.ExStyle |= 0x08000000 | 0x00000080; // no activation, not in Alt+Tab
                return parameters;
            }
        }

        private async void InitializeAsync()
        {
            try
            {
                // A new sign-in gets its own profile and replaces the kept one only when it succeeds.
                _userDataFolder = _renew ? _profile
                    : _profile != null ? _profile + ".new"
                    : Path.Combine(Path.GetTempPath(), "Encore-login-" + Guid.NewGuid().ToString("N"));
                if (_profile != null && !_renew) TryDeleteDirectory(_userDataFolder!);

                try
                {
                    var env = await CoreWebView2Environment.CreateAsync(null, _userDataFolder);
                    var controllerOptions = env.CreateCoreWebView2ControllerOptions();
                    controllerOptions.IsInPrivateModeEnabled = _profile == null;
                    await _webView.EnsureCoreWebView2Async(env, controllerOptions);
                }
                catch (Exception ex)
                {
                    Console.Error.WriteLine("WebView2 is unavailable: " + ex.Message);
                    Environment.ExitCode = WebView2UnavailableExitCode;
                    Close();
                    return;
                }

                _webView.CoreWebView2.SourceChanged += OnSourceChanged;
                _extractionTimer.Tick += async (_, _) => await ExtractForCurrentSourceAsync();
                _extractionTimer.Start();
                string loginUrl = _provider == "spotify"
                    ? "https://accounts.spotify.com/login?continue=https%3A%2F%2Fopen.spotify.com%2F"
                    : _renew ? "https://accounts.google.com/ServiceLogin?passive=true&continue=https%3A%2F%2Fmusic.youtube.com%2F"
                    : _loginUrl ?? "https://accounts.google.com/ServiceLogin?continue=https://music.youtube.com";
                _webView.CoreWebView2.Navigate(loginUrl);
            }
            catch (Exception ex)
            {
                Console.Error.WriteLine("Login initialization failed: " + ex.Message);
                Close();
            }
        }

        protected override void OnFormClosed(FormClosedEventArgs e)
        {
            _extractionTimer.Dispose();
            _webView.Dispose();
            if (_profile == null)
            {
                if (_userDataFolder != null) TryDeleteDirectory(_userDataFolder);
            }
            else if (!_renew)
            {
                if (_completion.IsCompleted) KeepProfile(_userDataFolder!, _profile);
                else TryDeleteDirectory(_userDataFolder!);
            }
            base.OnFormClosed(e);
        }

        private static void KeepProfile(string fresh, string kept)
        {
            // The browser needs a moment to write its cookies and let go of the folder.
            for (int attempt = 0; attempt < 40; attempt++)
            {
                try
                {
                    if (Directory.Exists(kept)) Directory.Delete(kept, true);
                    Directory.Move(fresh, kept);
                    return;
                }
                catch
                {
                    System.Threading.Thread.Sleep(250);
                }
            }
            Console.Error.WriteLine("The sign-in profile could not be kept.");
        }

        private static void TryDeleteDirectory(string path)
        {
            for (int attempt = 0; attempt < 5 && Directory.Exists(path); attempt++)
            {
                try
                {
                    Directory.Delete(path, true);
                }
                catch
                {
                    System.Threading.Thread.Sleep(200);
                }
            }
        }

        private async void OnSourceChanged(object? sender, CoreWebView2SourceChangedEventArgs e)
        {
            await ExtractForCurrentSourceAsync();
        }

        private async Task ExtractForCurrentSourceAsync()
        {
            if (_completion.IsCompleted || _extracting || IsDisposed || _webView.CoreWebView2 == null) return;
            if (_renew && DateTime.UtcNow - _started > TimeSpan.FromSeconds(45))
            {
                Close();
                return;
            }
            _extracting = true;
            try
            {
                var uri = new Uri(_webView.CoreWebView2.Source);
                if (uri.Scheme != "https") return;
                if (_provider == "spotify" && uri.Host == "open.spotify.com") await TryExtractSpotifyAsync();
                else if (_provider != "spotify" && uri.Host == "music.youtube.com") await TryExtractAsync();
            }
            finally
            {
                _extracting = false;
            }
        }

        private async Task TryExtractSpotifyAsync()
        {
            try
            {
                var cookies = await _webView.CoreWebView2.CookieManager.GetCookiesAsync("https://open.spotify.com");
                var sessionCookie = cookies.FirstOrDefault(cookie => cookie.Name == "sp_dc")?.Value;
                if (string.IsNullOrWhiteSpace(sessionCookie)) return;

                var result = new { spotifyCookie = sessionCookie };
                if (WriteResult(result))
                {
                    _webView.CoreWebView2.CookieManager.DeleteAllCookies();
                    Close();
                }
            }
            catch (Exception ex)
            {
                Console.Error.WriteLine("Spotify extraction failed: " + ex.Message);
            }
        }

        private async Task TryExtractAsync()
        {
            try
            {
                var cookieManager = _webView.CoreWebView2.CookieManager;

                var musicCookies = await cookieManager.GetCookiesAsync("https://music.youtube.com");
                var youtubeCookies = await cookieManager.GetCookiesAsync("https://www.youtube.com");

                var allCookies = new Dictionary<string, string>();
                foreach (var c in youtubeCookies) allCookies[c.Name] = c.Value;
                foreach (var c in musicCookies) allCookies[c.Name] = c.Value;

                // Google adds these a little after the first ones, and the sign-in is short-lived without them.
                bool complete = allCookies.ContainsKey("LOGIN_INFO") && allCookies.Keys.Any(name => name.EndsWith("PSIDTS"));
                if (allCookies.ContainsKey("SAPISID") || allCookies.ContainsKey("__Secure-3PAPISID")) _signedInSince ??= DateTime.UtcNow;
                var waited = _signedInSince == null ? TimeSpan.Zero : DateTime.UtcNow - _signedInSince.Value;
                if (_renew ? waited < TimeSpan.FromSeconds(5) : !complete && waited < TimeSpan.FromSeconds(8)) return;

                // Read one page snapshot; cookies can arrive before ytcfg is populated.
                string snapshot = await _webView.CoreWebView2.ExecuteScriptAsync(@"(() => {
                    const yt = window.yt?.config_;
                    const cfg = window.ytcfg?.data_;
                    const index = yt?.SESSION_INDEX ?? cfg?.SESSION_INDEX;
                    return {
                        visitorData: yt?.VISITOR_DATA || cfg?.VISITOR_DATA,
                        dataSyncId: yt?.DATASYNC_ID || cfg?.DATASYNC_ID,
                        authUser: index == null ? null : String(index),
                        loggedIn: !!(yt?.LOGGED_IN ?? cfg?.LOGGED_IN)
                    };
                })()");
                if (_renew && !snapshot.Contains("\"loggedIn\":true")) return;
                var result = LoginCompletion.ReadYouTubeCredentials(allCookies, snapshot);
                if (result != null && WriteResult(result))
                {
                    if (_profile == null) cookieManager.DeleteAllCookies();
                    Close();
                }
            }
            catch (Exception ex)
            {
                Console.Error.WriteLine("Extraction failed: " + ex.Message);
            }
        }

        private bool WriteResult<T>(T result) => _completion.TryWrite(result, payload =>
        {
            string json = JsonSerializer.Serialize(payload);
            if (_outputPath == null)
            {
                Console.Out.Write(json);
                Console.Out.Flush();
            }
            else
            {
                File.WriteAllText(_outputPath, json);
            }
        });
    }
}
