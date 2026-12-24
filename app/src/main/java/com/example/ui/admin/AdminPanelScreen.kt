package com.example.ui.admin

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.MainViewModel
import com.example.ui.Screen
import com.example.ui.theme.XtreamAmber
import com.example.ui.theme.XtreamBlack
import com.example.ui.theme.XtreamBorder
import com.example.ui.theme.XtreamGoldLight
import com.example.ui.theme.XtreamSurfaceCard
import com.example.ui.theme.XtreamTextPrimary
import com.example.ui.theme.XtreamTextSecondary

@Composable
fun AdminPanelScreen(viewModel: MainViewModel) {
    val isAdminAuthenticated by viewModel.isAdminAuthenticated.collectAsState()
    val firebaseAdminEmail by viewModel.firebaseAdminEmail.collectAsState()
    val isVerifiedAdmin = isAdminAuthenticated && MainViewModel.isAdminEmail(firebaseAdminEmail)

    if (isVerifiedAdmin) {
        AdminContent(viewModel = viewModel)
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(XtreamBlack)
                .padding(24.dp)
                .testTag("admin_access_denied_403"),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = XtreamSurfaceCard,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, XtreamBorder)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "Access Denied",
                        tint = XtreamAmber,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = "403 • अनुमति नहीं है",
                        style = MaterialTheme.typography.titleLarge,
                        color = XtreamGoldLight,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "केवल अधिकृत XtreamGO एडमिन खाता (${MainViewModel.OWNER_ADMIN_EMAIL}) सुरक्षित साइन-इन के बाद ही इस पैनल को खोल सकता है।",
                        style = MaterialTheme.typography.bodyMedium,
                        color = XtreamTextSecondary,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = { viewModel.navigateTo(Screen.HOME) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = XtreamAmber,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("admin_403_back_btn")
                    ) {
                        Text(
                            text = "होम पर वापस जाएं",
                            fontWeight = FontWeight.Bold,
                            color = Color.Black
                        )
                    }
                }
            }
        }
    }
}
